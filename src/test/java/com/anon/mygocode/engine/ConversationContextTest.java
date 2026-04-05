package com.anon.mygocode.engine;

import com.anon.mygocode.config.AppConfig;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.message.SystemMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ConversationContextTest {

    private AppConfig config;
    private ConversationContext context;

    @BeforeEach
    void setUp() {
        config = AppConfig.builder().build();
        context = new ConversationContext(config, "You are a helpful assistant.");
    }

    @Test
    void addMessage_increasesCount() {
        context.addMessage(new UserMessage("hello"));
        assertThat(context.getMessageCount()).isEqualTo(1);
    }

    @Test
    void getMessagesWithSystem_prependsSystemPrompt() {
        context.addMessage(new UserMessage("hello"));
        var all = context.getMessagesWithSystem();
        assertThat(all).hasSize(2);
        assertThat(all.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(all.get(1)).isInstanceOf(UserMessage.class);
    }

    @Test
    void getMessagesWithSystem_noSystemPrompt_onlyUserMessages() {
        context.setSystemPrompt(null);
        context.addMessage(new UserMessage("hello"));
        assertThat(context.getMessagesWithSystem()).hasSize(1);
    }

    @Test
    void clearMessages_removesAllMessages() {
        context.addMessage(new UserMessage("hello"));
        context.clearMessages();
        assertThat(context.getMessageCount()).isEqualTo(0);
    }

    @Test
    void getMessages_isUnmodifiable() {
        var messages = context.getMessages();
        assertThat(messages).isUnmodifiable();
    }

    @Test
    void replaceMessages_replacesAllContent() {
        context.addMessage(new UserMessage("old"));
        context.replaceMessages(java.util.List.of(new UserMessage("new")));
        assertThat(context.getMessageCount()).isEqualTo(1);
    }
}
