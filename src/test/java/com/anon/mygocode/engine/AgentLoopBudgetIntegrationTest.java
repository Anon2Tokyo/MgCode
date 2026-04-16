package com.anon.mygocode.engine;

import com.anon.mygocode.budget.*;
import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.llm.LLMClient;
import com.anon.mygocode.llm.LlmCallResult;
import com.anon.mygocode.permissions.DefaultPermissionChecker;
import com.anon.mygocode.tools.ToolRegistry;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class AgentLoopBudgetIntegrationTest {

    @Test
    void run_budgetBlock_preventsLlmCall() {
        BudgetPolicy policy = new BudgetPolicy(
                true, true, 0.8, 0.8, 5_000,
                10, 10, 10,
                true, CircuitBreakerKeyScope.SESSION, 5, 300_000, 3
        );
        BudgetManager budgetManager = new DefaultBudgetManager(
                policy,
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        StubLlmClient llm = new StubLlmClient("ok", TokenUsage.of(1, 1));
        AgentLoop loop = new AgentLoop(llm, new ToolRegistry(), new DefaultPermissionChecker(), budgetManager);

        ConversationContext ctx = new ConversationContext(AppConfig.builder().maxTokens(8192).build(), "sys");
        ctx.setSessionId("session-a");
        ctx.addMessage(UserMessage.from("this request is long enough to exceed tiny task budget"));

        CapturingListener listener = new CapturingListener();
        loop.run(ctx, listener);

        assertThat(llm.callCount.get()).isZero();
        assertThat(listener.lastError).contains("Budget exceeded");
    }

    @Test
    void run_success_recordsUsageInSessionSnapshot() {
        BudgetManager budgetManager = new DefaultBudgetManager(
                BudgetPolicy.defaults(),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        StubLlmClient llm = new StubLlmClient("done", TokenUsage.of(20, 10));
        AgentLoop loop = new AgentLoop(llm, new ToolRegistry(), new DefaultPermissionChecker(), budgetManager);

        ConversationContext ctx = new ConversationContext(AppConfig.builder().maxTokens(256).build(), "sys");
        ctx.setSessionId("session-b");
        ctx.addMessage(UserMessage.from("hello"));

        loop.run(ctx, new CapturingListener());

        BudgetSnapshot snapshot = budgetManager.snapshotBySession("session-b");
        assertThat(llm.callCount.get()).isEqualTo(1);
        assertThat(snapshot.sessionUsedTokens()).isEqualTo(30);
        assertThat(snapshot.actualCostUsd()).isGreaterThan(0.0);
    }

    private static class StubLlmClient implements LLMClient {
        private final String text;
        private final TokenUsage usage;
        private final AtomicInteger callCount = new AtomicInteger(0);

        private StubLlmClient(String text, TokenUsage usage) {
            this.text = text;
            this.usage = usage;
        }

        @Override
        public LlmCallResult streamGenerate(List<ChatMessage> messages, List<ToolSpecification> tools, Consumer<String> onToken) {
            callCount.incrementAndGet();
            onToken.accept(text);
            return new LlmCallResult(AiMessage.from(text), usage, 10, "req-" + callCount.get());
        }

        @Override
        public String getModelName() {
            return "claude-sonnet-4-6";
        }

        @Override
        public String getProviderName() {
            return "anthropic";
        }
    }

    private static class CapturingListener implements AgentEventListener {
        private String lastError;

        @Override
        public void onToken(String token) {}

        @Override
        public void onToolCall(String toolName, String inputJson) {}

        @Override
        public void onToolExecuting(String toolName, String activityDescription) {}

        @Override
        public void onToolResult(String toolName, String resultSummary, boolean success) {}

        @Override
        public void onError(String message) {
            lastError = message;
        }
    }
}

