package com.anon.mygocode.compact;

import com.anon.mygocode.llm.LLMClient;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.message.AiMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * Compresses conversation context when approaching token limits.
 * Keeps recent messages intact; replaces older messages with a LLM-generated summary.
 *
 * New capability: attaches outside the AgentLoop — loop is unchanged.
 */
public class CompactService {

    public static final int COMPACT_THRESHOLD_TOKENS = 100_000;
    public static final int MIN_RECENT_MESSAGES = 6;

    private final LLMClient llmClient;

    public CompactService(LLMClient llmClient) {
        this.llmClient = llmClient;
    }

    /**
     * Rough token estimate: 1 token ≈ 4 characters.
     */
    public int estimateTokens(List<ChatMessage> messages) {
        return messages.stream()
                .mapToInt(m -> estimateMessageTokens(m))
                .sum();
    }

    public boolean shouldCompact(List<ChatMessage> messages) {
        return estimateTokens(messages) > COMPACT_THRESHOLD_TOKENS;
    }

    /**
     * Compacts the message list in-place.
     * Keeps the last MIN_RECENT_MESSAGES messages; summarises the rest.
     *
     * @return true if compaction was performed
     */
    public boolean compact(List<ChatMessage> messages) {
        if (messages.size() <= MIN_RECENT_MESSAGES) return false;

        int splitPoint = messages.size() - MIN_RECENT_MESSAGES;
        List<ChatMessage> toSummarise = new ArrayList<>(messages.subList(0, splitPoint));
        List<ChatMessage> toKeep = new ArrayList<>(messages.subList(splitPoint, messages.size()));

        String summary = generateSummary(toSummarise);

        messages.clear();
        messages.add(UserMessage.from(
                "[Context compacted — summary of earlier conversation]\n" + summary));
        messages.addAll(toKeep);
        return true;
    }

    // -------------------------------------------------------------------------

    private String generateSummary(List<ChatMessage> messages) {
        List<ChatMessage> summaryRequest = new ArrayList<>();
        summaryRequest.add(UserMessage.from(buildSummaryPrompt(messages)));
        try {
            StringBuilder sb = new StringBuilder();
            var result = llmClient.streamGenerate(summaryRequest, List.of(), sb::append);
            if (sb.length() > 0) {
                return sb.toString();
            }
            if (result != null && result.aiMessage() != null && result.aiMessage().text() != null) {
                return result.aiMessage().text();
            }
            return "(summary unavailable: empty LLM response)";
        } catch (Exception e) {
            return "(summary unavailable: " + e.getMessage() + ")";
        }
    }

    private String buildSummaryPrompt(List<ChatMessage> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("Summarise the following conversation for context compaction.\n");
        sb.append("Include: primary request, key technical decisions, files changed, errors fixed.\n\n");
        for (ChatMessage m : messages) {
            sb.append(formatMessage(m)).append("\n");
        }
        return sb.toString();
    }

    private String formatMessage(ChatMessage m) {
        if (m instanceof UserMessage um) return "User: " + getText(um.contents());
        if (m instanceof AiMessage am) return "Assistant: " + (am.text() != null ? am.text() : "[tool calls]");
        return m.getClass().getSimpleName() + ": (content)";
    }

    private String getText(List<?> contents) {
        if (contents == null || contents.isEmpty()) return "";
        return contents.stream()
                .filter(c -> c instanceof dev.langchain4j.data.message.TextContent)
                .map(c -> ((dev.langchain4j.data.message.TextContent) c).text())
                .findFirst().orElse("");
    }

    private int estimateMessageTokens(ChatMessage m) {
        if (m instanceof UserMessage um) return getText(um.contents()).length() / 4 + 4;
        if (m instanceof AiMessage am) return (am.text() != null ? am.text().length() : 0) / 4 + 4;
        if (m instanceof SystemMessage sm) return sm.text().length() / 4 + 4;
        return 10;
    }
}
