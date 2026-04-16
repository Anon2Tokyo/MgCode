package com.anon.mygocode.engine;

import com.anon.mygocode.permissions.PermissionChecker;
import com.anon.mygocode.tools.Tool;
import com.anon.mygocode.tools.ToolRegistry;
import com.anon.mygocode.tools.ToolResult;
import com.anon.mygocode.llm.LLMClient;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;

import java.util.ArrayList;
import java.util.List;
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
    private final AtomicBoolean aborted = new AtomicBoolean(false);

    public AgentLoop(LLMClient llmClient, ToolRegistry toolRegistry, PermissionChecker permissionChecker) {
        this.llmClient = llmClient;
        this.toolRegistry = toolRegistry;
        this.permissionChecker = permissionChecker;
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

        while (!aborted.get()) {
            // 1. Call LLM with streaming
            AiMessage aiMessage = llmClient.streamGenerate(
                    context.getMessagesWithSystem(),
                    toolRegistry.getToolSpecifications(),
                    listener::onToken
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
}
