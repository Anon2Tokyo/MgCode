package com.anon.mygocode.llm;

import com.anon.mygocode.budget.TokenUsage;
import dev.langchain4j.data.message.AiMessage;

public record LlmCallResult(
        AiMessage aiMessage,
        TokenUsage usage,
        long latencyMs,
        String providerRequestId
) {}

