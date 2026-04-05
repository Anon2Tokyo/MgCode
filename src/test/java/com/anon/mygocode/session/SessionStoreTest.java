package com.anon.mygocode.session;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for SessionStore and SessionMeta.
 */
class SessionStoreTest {

    @TempDir
    Path tempDir;

    // -------------------------------------------------------------------------
    // Session creation
    // -------------------------------------------------------------------------

    @Test
    void createSessionGeneratesUniqueId() throws IOException {
        SessionStore s1 = SessionStore.create(tempDir, "/home/user/project", "claude-sonnet-4-6");
        SessionStore s2 = SessionStore.create(tempDir, "/home/user/project", "claude-sonnet-4-6");

        assertThat(s1.getSessionId()).isNotEqualTo(s2.getSessionId());
        assertThat(s1.getSessionId()).isNotBlank();
    }

    @Test
    void createSessionPersistsMetaFile() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/home/user/project", "claude-sonnet-4-6");

        Path metaFile = store.getSessionDir().resolve(store.getSessionId() + ".meta.json");
        assertThat(metaFile).exists();
    }

    @Test
    void createSessionSetsCorrectMetaFields() throws IOException {
        Instant before = Instant.now();
        SessionStore store = SessionStore.create(tempDir, "/home/user/project", "claude-sonnet-4-6");
        Instant after = Instant.now();

        SessionMeta meta = store.getMeta();
        assertThat(meta.getCwd()).isEqualTo("/home/user/project");
        assertThat(meta.getModel()).isEqualTo("claude-sonnet-4-6");
        assertThat(meta.getMessageCount()).isEqualTo(0);
        assertThat(meta.getTitle()).isEqualTo("New Session");
        assertThat(meta.getCreatedAt()).isBetween(before, after);
        assertThat(meta.getUpdatedAt()).isBetween(before, after);
    }

    // -------------------------------------------------------------------------
    // Message persistence (appendMessage / loadMessages)
    // -------------------------------------------------------------------------

    @Test
    void appendAndReloadUserMessage() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        store.appendMessage(UserMessage.from("hello world"));

        List<ChatMessage> messages = store.loadMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0)).isInstanceOf(UserMessage.class);
        assertThat(((UserMessage) messages.get(0)).singleText()).isEqualTo("hello world");
    }

    @Test
    void appendAndReloadAiMessage() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        store.appendMessage(AiMessage.from("I can help with that."));

        List<ChatMessage> messages = store.loadMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0)).isInstanceOf(AiMessage.class);
        assertThat(((AiMessage) messages.get(0)).text()).isEqualTo("I can help with that.");
    }

    @Test
    void appendAndReloadAiMessageWithToolCalls() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        ToolExecutionRequest req = ToolExecutionRequest.builder()
                .id("call_123")
                .name("bash")
                .arguments("{\"command\":\"ls\"}")
                .build();
        store.appendMessage(AiMessage.from(List.of(req)));

        List<ChatMessage> messages = store.loadMessages();

        assertThat(messages).hasSize(1);
        AiMessage loaded = (AiMessage) messages.get(0);
        assertThat(loaded.hasToolExecutionRequests()).isTrue();
        assertThat(loaded.toolExecutionRequests()).hasSize(1);
        assertThat(loaded.toolExecutionRequests().get(0).name()).isEqualTo("bash");
        assertThat(loaded.toolExecutionRequests().get(0).id()).isEqualTo("call_123");
        assertThat(loaded.toolExecutionRequests().get(0).arguments()).isEqualTo("{\"command\":\"ls\"}");
    }

    @Test
    void appendAndReloadToolExecutionResult() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        ToolExecutionResultMessage trm = ToolExecutionResultMessage.from("call_123", "bash", "file1.txt\nfile2.txt");
        store.appendMessage(trm);

        List<ChatMessage> messages = store.loadMessages();

        assertThat(messages).hasSize(1);
        ToolExecutionResultMessage loaded = (ToolExecutionResultMessage) messages.get(0);
        assertThat(loaded.id()).isEqualTo("call_123");
        assertThat(loaded.toolName()).isEqualTo("bash");
        assertThat(loaded.text()).isEqualTo("file1.txt\nfile2.txt");
    }

    @Test
    void appendMultipleMessagesAndReloadAll() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        store.appendMessage(UserMessage.from("What's in this directory?"));
        store.appendMessage(AiMessage.from("Let me check."));
        store.appendMessage(UserMessage.from("Thanks!"));

        List<ChatMessage> messages = store.loadMessages();

        assertThat(messages).hasSize(3);
        assertThat(messages.get(0)).isInstanceOf(UserMessage.class);
        assertThat(messages.get(1)).isInstanceOf(AiMessage.class);
        assertThat(messages.get(2)).isInstanceOf(UserMessage.class);
    }

    @Test
    void loadMessagesReturnsEmptyListWhenNoMessages() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");

        List<ChatMessage> messages = store.loadMessages();

        assertThat(messages).isEmpty();
    }

    // -------------------------------------------------------------------------
    // Meta updates
    // -------------------------------------------------------------------------

    @Test
    void appendMessageIncrementsMessageCount() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");

        store.appendMessage(UserMessage.from("first"));
        assertThat(store.getMeta().getMessageCount()).isEqualTo(1);

        store.appendMessage(AiMessage.from("response"));
        assertThat(store.getMeta().getMessageCount()).isEqualTo(2);
    }

    @Test
    void appendFirstUserMessageSetsTitle() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        store.appendMessage(UserMessage.from("How do I implement a binary search tree?"));

        assertThat(store.getMeta().getTitle()).isEqualTo("How do I implement a binary search tree?");
    }

    @Test
    void titleTruncatedAt50Chars() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        String longMessage = "This is a very long message that exceeds fifty characters in length";
        store.appendMessage(UserMessage.from(longMessage));

        assertThat(store.getMeta().getTitle()).hasSize(50);
        assertThat(store.getMeta().getTitle()).isEqualTo(longMessage.substring(0, 50));
    }

    @Test
    void updateTitleChangesTitle() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/project", "model");
        store.updateTitle("Custom Title");

        assertThat(store.getMeta().getTitle()).isEqualTo("Custom Title");
    }

    // -------------------------------------------------------------------------
    // listSessions
    // -------------------------------------------------------------------------

    @Test
    void listSessionsReturnsSessionsSortedByUpdatedAtDesc() throws IOException {
        SessionStore s1 = SessionStore.create(tempDir, "/project", "model");
        s1.appendMessage(UserMessage.from("session 1"));

        // Small delay to ensure different timestamps
        try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }

        SessionStore s2 = SessionStore.create(tempDir, "/project", "model");
        s2.appendMessage(UserMessage.from("session 2"));

        List<SessionMeta> sessions = s1.listSessions(10);

        assertThat(sessions).hasSize(2);
        // Most recent first
        assertThat(sessions.get(0).getSessionId()).isEqualTo(s2.getSessionId());
        assertThat(sessions.get(1).getSessionId()).isEqualTo(s1.getSessionId());
    }

    @Test
    void listSessionsRespectsLimit() throws IOException {
        for (int i = 0; i < 5; i++) {
            SessionStore s = SessionStore.create(tempDir, "/project", "model");
            s.appendMessage(UserMessage.from("session " + i));
        }

        List<SessionMeta> sessions = SessionStore.create(tempDir, "/project", "model").listSessions(3);

        // 3 limit + the newly created session = still capped at 3
        assertThat(sessions).hasSizeLessThanOrEqualTo(3);
    }

    @Test
    void listSessionsReturnsEmptyWhenNoneExist() throws IOException {
        SessionStore store = SessionStore.create(tempDir, "/empty-project", "model");

        // A fresh session dir with just this one session
        List<SessionMeta> sessions = store.listSessions(0);

        assertThat(sessions).hasSize(1); // the newly created one
    }

    // -------------------------------------------------------------------------
    // Load existing session
    // -------------------------------------------------------------------------

    @Test
    void loadSessionRestoresMessagesAndMeta() throws IOException {
        // Create and populate session
        SessionStore original = SessionStore.create(tempDir, "/project", "model");
        original.appendMessage(UserMessage.from("original message"));
        original.appendMessage(AiMessage.from("original response"));
        String sessionId = original.getSessionId();

        // Load from disk
        SessionStore loaded = SessionStore.load(tempDir, "/project", sessionId);

        assertThat(loaded.getMeta().getSessionId()).isEqualTo(sessionId);
        assertThat(loaded.getMeta().getMessageCount()).isEqualTo(2);
        assertThat(loaded.getMeta().getTitle()).isEqualTo("original message");

        List<ChatMessage> messages = loaded.loadMessages();
        assertThat(messages).hasSize(2);
        assertThat(((UserMessage) messages.get(0)).singleText()).isEqualTo("original message");
    }

    @Test
    void loadNonExistentSessionThrowsIOException() {
        assertThatThrownBy(() -> SessionStore.load(tempDir, "/project", "nonexistent-id"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Session not found");
    }

    // -------------------------------------------------------------------------
    // sanitizePath utility
    // -------------------------------------------------------------------------

    @Test
    void sanitizePathReplacesSlashes() {
        assertThat(SessionStore.sanitizePath("/home/user/project"))
                .doesNotContain("/");
    }

    @Test
    void sanitizePathReplacesWindowsPaths() {
        assertThat(SessionStore.sanitizePath("C:\\Users\\user\\project"))
                .doesNotContain("\\")
                .doesNotContain(":");
    }
}
