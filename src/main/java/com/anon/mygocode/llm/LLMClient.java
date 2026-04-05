package com.anon.mygocode.llm;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;

import java.util.List;
import java.util.function.Consumer;

/**
 * LLM client abstraction over LangChain4j.
 * Used by AgentLoop for streaming API calls.
 * Only the low-level streaming API is used — no AiServices.
 */
public interface LLMClient {

    /**
     * Generates a response with streaming token output.
     *
     * @param messages    conversation history
     * @param tools       available tool specifications
     * @param onToken     callback called for each streamed token
     * @return complete AI message (text + tool execution requests)
     */
    AiMessage streamGenerate(
            List<ChatMessage> messages,
            List<ToolSpecification> tools,
            Consumer<String> onToken
    );

    /**
     * Returns the model name being used.
     */
    String getModelName();
}
