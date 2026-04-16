package com.anon.mygocode.llm.provider;

import com.anon.mygocode.budget.TokenUsage;
import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.llm.LLMClient;
import com.anon.mygocode.llm.LlmCallResult;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.model.StreamingResponseHandler;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Anthropic implementation of LLMClient using LangChain4j streaming API.
 * Uses low-level StreamingChatLanguageModel — no AiServices.
 */
public class AnthropicLLMClient implements LLMClient {

    private final AnthropicStreamingChatModel model;
    private final String modelName;

    public AnthropicLLMClient(AppConfig config) {
        this.modelName = config.getModel();
        AnthropicStreamingChatModel.AnthropicStreamingChatModelBuilder builder =
                AnthropicStreamingChatModel.builder()
                        .apiKey(config.getApiKey())
                        .modelName(config.getModel())
                        .maxTokens(config.getMaxTokens());

        if (config.getBaseUrl() != null) {
            builder.baseUrl(config.getBaseUrl());
        }

        this.model = builder.build();
    }

    @Override
    public LlmCallResult streamGenerate(
            List<ChatMessage> messages,
            List<ToolSpecification> tools,
            Consumer<String> onToken) {

        long startNanos = System.nanoTime();
        CompletableFuture<Response<AiMessage>> future = new CompletableFuture<>();

        StreamingResponseHandler<AiMessage> handler = new StreamingResponseHandler<>() {
            @Override
            public void onNext(String token) {
                onToken.accept(token);
            }

            @Override
            public void onComplete(Response<AiMessage> response) {
                future.complete(response);
            }

            @Override
            public void onError(Throwable error) {
                future.completeExceptionally(error);
            }
        };

        if (tools != null && !tools.isEmpty()) {
            model.generate(messages, tools, handler);
        } else {
            model.generate(messages, handler);
        }

        try {
            Response<AiMessage> response = future.get();
            long latencyMs = (System.nanoTime() - startNanos) / 1_000_000;
            return new LlmCallResult(
                    response.content(),
                    toBudgetUsage(response.tokenUsage()),
                    latencyMs,
                    extractRequestId(response.metadata())
            );
        } catch (Exception e) {
            throw new RuntimeException("LLM streaming failed: " + e.getMessage(), e);
        }
    }

    @Override
    public String getModelName() {
        return modelName;
    }

    @Override
    public String getProviderName() {
        return "anthropic";
    }

    private TokenUsage toBudgetUsage(dev.langchain4j.model.output.TokenUsage usage) {
        if (usage == null) {
            return TokenUsage.of(0, 0);
        }
        long input = usage.inputTokenCount() != null ? usage.inputTokenCount() : 0;
        long output = usage.outputTokenCount() != null ? usage.outputTokenCount() : 0;
        return TokenUsage.of(input, output);
    }

    private String extractRequestId(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return null;
        }
        Object requestId = metadata.get("requestId");
        if (requestId == null) {
            requestId = metadata.get("id");
        }
        return requestId != null ? String.valueOf(requestId) : null;
    }
}
