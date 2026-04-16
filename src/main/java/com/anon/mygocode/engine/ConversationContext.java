package com.anon.mygocode.engine;

import com.anon.mygocode.config.AppConfig;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Holds all conversation state: messages, config, system prompt.
 * The AgentLoop is stateless — it reads and modifies this context.
 *
 * Design principle: all state lives here, the loop itself has none.
 */
public class ConversationContext {

    private final List<ChatMessage> messages = new ArrayList<>();
    private final AppConfig config;
    private String systemPrompt;
    private String sessionId = "default-session";

    public ConversationContext(AppConfig config, String systemPrompt) {
        this.config = config;
        this.systemPrompt = systemPrompt;
    }

    public void addMessage(ChatMessage message) {
        messages.add(message);
    }

    public List<ChatMessage> getMessages() {
        return Collections.unmodifiableList(messages);
    }

    /**
     * Returns messages with system prompt prepended.
     * Used by AgentLoop when calling the LLM.
     */
    public List<ChatMessage> getMessagesWithSystem() {
        List<ChatMessage> all = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            all.add(new SystemMessage(systemPrompt));
        }
        all.addAll(messages);
        return Collections.unmodifiableList(all);
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public AppConfig getConfig() {
        return config;
    }

    public int getMessageCount() {
        return messages.size();
    }

    /** Removes all messages (keeps system prompt and config). */
    public void clearMessages() {
        messages.clear();
    }

    /** Replaces all messages (used by CompactService after summarization). */
    public void replaceMessages(List<ChatMessage> newMessages) {
        messages.clear();
        messages.addAll(newMessages);
    }

    /**
     * Appends a skill prompt to the system prompt (progressive disclosure).
     * Called by LoadSkillTool or SlashCommandHandler when a skill is activated.
     * AgentLoop sees the updated system prompt on the next LLM call.
     */
    public void activateSkill(String skillPrompt) {
        if (skillPrompt != null && !skillPrompt.isBlank()) {
            this.systemPrompt = this.systemPrompt + "\n\n" + skillPrompt;
        }
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            this.sessionId = sessionId;
        }
    }
}
