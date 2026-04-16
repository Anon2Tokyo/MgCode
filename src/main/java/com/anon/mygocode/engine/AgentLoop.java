package com.anon.mygocode.engine;

import com.anon.mygocode.budget.BudgetCheckResult;
import com.anon.mygocode.budget.BudgetDecision;
import com.anon.mygocode.budget.BudgetKey;
import com.anon.mygocode.budget.BudgetManager;
import com.anon.mygocode.permissions.PermissionChecker;
import com.anon.mygocode.tools.Tool;
import com.anon.mygocode.tools.ToolRegistry;
import com.anon.mygocode.tools.ToolResult;
import com.anon.mygocode.llm.LLMClient;
import com.anon.mygocode.llm.LlmCallResult;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Core agent loop: stateless "call API -> execute tools -> call API" cycle.
 * <p>
 * Design principles:
 * - This class holds NO conversation state (all state is in ConversationContext)
 * - New capabilities are added OUTSIDE this loop (tools, prompts, state)
 * - This loop should rarely if ever change after initial implementation
 * - The model owns reasoning; external systems own state and boundaries
 */
public class AgentLoop {

    private final LLMClient llmClient;
    private final ToolRegistry toolRegistry;
    private final PermissionChecker permissionChecker;
    private final BudgetManager budgetManager;
    private final AtomicBoolean aborted = new AtomicBoolean(false);

    public AgentLoop(LLMClient llmClient,
                     ToolRegistry toolRegistry,
                     PermissionChecker permissionChecker,
                     BudgetManager budgetManager) {
        this.llmClient = llmClient;
        this.toolRegistry = toolRegistry;
        this.permissionChecker = permissionChecker;
        this.budgetManager = budgetManager;
    }

    /**
     * Runs the agent loop for the given conversation context.
     * Blocks until the model stops calling tools.
     *
     * @param context  all conversation state (messages, config, system prompt)
     * @param listener event callbacks for terminal rendering
     */
    public void run(ConversationContext context, AgentEventListener listener) {
        aborted.set(false);
        String taskId = UUID.randomUUID().toString();
        int llmCallSeq = 0;

        while (!aborted.get()) {
            BudgetKey budgetKey = new BudgetKey(context.getSessionId(), taskId, "agent-loop");
            BudgetCheckResult budgetCheck = budgetManager.preflight(
                    budgetKey,
                    estimateInputTokens(context),
                    Math.max(0, context.getConfig().getMaxTokens()),
                    llmClient.getModelName()
            );

            if (budgetCheck.decision() == BudgetDecision.BLOCK) {
                listener.onError("Budget exceeded: " + budgetCheck.reason());
                break;
            }
            if (budgetCheck.decision() == BudgetDecision.WARN && !budgetCheck.warnings().isEmpty()) {
                listener.onError("Budget warning: " + String.join(", ", budgetCheck.warnings()));
            }
            if (budgetCheck.decision() == BudgetDecision.DELAY && budgetCheck.delayMs() > 0) {
                listener.onError("Budget pressure detected, delaying " + budgetCheck.delayMs() + "ms");
                try {
                    Thread.sleep(budgetCheck.delayMs());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    listener.onError("Interrupted during budget backpressure delay");
                    break;
                }
            }

            // 1. Call LLM with streaming
            LlmCallResult callResult = llmClient.streamGenerate(
                    context.getMessagesWithSystem(),
                    toolRegistry.getToolSpecifications(),
                    listener::onToken
            );
            llmCallSeq++;
            AiMessage aiMessage = callResult.aiMessage();
            budgetManager.recordActual(
                    budgetKey,
                    callResult.usage(),
                    llmClient.getProviderName(),
                    llmClient.getModelName(),
                    buildIdempotencyKey(budgetKey, llmCallSeq, llmClient.getModelName(), callResult.providerRequestId())
            );

            // 2. Add AI response to context
            context.addMessage(aiMessage);

            // 3. If no tool calls, we're done
            if (!aiMessage.hasToolExecutionRequests()) {
                break;
            }

            // 4. Execute each tool call
            List<ToolExecutionResultMessage> results = executeToolCalls(
                    aiMessage.toolExecutionRequests(), listener
            );

            // 5. Add tool results to context and continue loop
            results.forEach(context::addMessage);
        }

        listener.onComplete();
    }

    long estimateInputTokens(ConversationContext context) {
        return context.getMessagesWithSystem().stream()
                .mapToLong(this::estimateMessageTokens)
                .sum();
    }

    String buildIdempotencyKey(BudgetKey key, int llmCallSeq, String model, String providerRequestId) {
        if (providerRequestId != null && !providerRequestId.isBlank()) {
            return key.sessionId() + ":" + key.taskId() + ":" + providerRequestId;
        }
        return key.sessionId() + ":" + key.taskId() + ":" + llmCallSeq + ":" + model;
    }

    /**
     * Signals the loop to stop after the current iteration.
     * Called on Ctrl+C or ESC.
     */
    public void abort() {
        aborted.set(true);
    }

    private List<ToolExecutionResultMessage> executeToolCalls(
            List<ToolExecutionRequest> requests, AgentEventListener listener) {

        List<ToolExecutionResultMessage> results = new ArrayList<>();

        for (ToolExecutionRequest request : requests) {
            if (aborted.get()) break;

            String toolName = request.name();
            String inputJson = request.arguments();

            // Notify listener of tool call
            listener.onToolCall(toolName, inputJson);

            // Permission check
            Tool tool = toolRegistry.getTool(toolName);
            if (tool == null) {
                String error = "Unknown tool: " + toolName;
                listener.onError(error);
                results.add(ToolExecutionResultMessage.from(request, error));
                continue;
            }

            if (!permissionChecker.check(tool, inputJson)) {
                String denied = "Permission denied for tool: " + toolName;
                listener.onToolResult(toolName, denied, false);
                results.add(ToolExecutionResultMessage.from(request, denied));
                continue;
            }

            // Execute tool
            String activity = tool.getActivityDescription(inputJson);
            listener.onToolExecuting(toolName, activity != null ? activity : "Executing " + toolName);

            ToolResult result = tool.execute(inputJson);
            listener.onToolResult(toolName, result.getSummary(), result.isSuccess());
            results.add(ToolExecutionResultMessage.from(request, result.getContent()));
        }

        return results;
    }

    private long estimateMessageTokens(ChatMessage message) {
        if (message instanceof UserMessage user) {
            return estimateText(user.singleText());
        }
        if (message instanceof AiMessage ai) {
            long textTokens = estimateText(ai.text());
            // Tool call JSON can also consume prompt tokens on the next round.
            if (ai.hasToolExecutionRequests()) {
                long toolTokens = ai.toolExecutionRequests().stream()
                        .mapToLong(req -> estimateText(req.name()) + estimateText(req.arguments()))
                        .sum();
                return textTokens + toolTokens;
            }
            return textTokens;
        }
        if (message instanceof ToolExecutionResultMessage toolResult) {
            return estimateText(toolResult.text());
        }
        if (message instanceof SystemMessage system) {
            return estimateText(system.text());
        }
        return 10;
    }

    private long estimateText(String text) {
        if (text == null || text.isBlank()) {
            return 4;
        }
        return (text.length() / 4L) + 4L;
    }
}
