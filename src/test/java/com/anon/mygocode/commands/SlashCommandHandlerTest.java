package com.anon.mygocode.commands;

import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.memory.MemoryService;
import com.anon.mygocode.session.SessionMeta;
import com.anon.mygocode.session.SessionStore;
import com.anon.mygocode.terminal.AnsiRenderer;
import com.anon.mygocode.tools.ToolRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SlashCommandHandlerTest {

    @Mock ConversationContext ctx;
    @Mock AppConfig config;
    @Mock SessionStore session;
    @Mock ToolRegistry registry;
    @Mock MemoryService memoryService;
    ByteArrayOutputStream outputCapture;
    AnsiRenderer renderer;
    SlashCommandHandler handler;

    @BeforeEach
    void setUp() {
        outputCapture = new ByteArrayOutputStream();
        renderer = new AnsiRenderer(new PrintStream(outputCapture));
        handler = new SlashCommandHandler(
            new SlashCommandHandler.CommandContext(ctx, config, session, registry, renderer, memoryService));
    }

    // -------------------------------------------------------------------------
    // handle() dispatch
    // -------------------------------------------------------------------------

    @Test
    void handle_unknownCommand_returnsFalseAndPrintsError() {
        boolean result = handler.handle("/unknown");

        assertThat(result).isFalse();
        assertThat(output()).contains("Unknown command").contains("/unknown");
    }

    @Test
    void handle_knownCommand_returnsTrue() {
        boolean result = handler.handle("/help");
        assertThat(result).isTrue();
    }

    @Test
    void handle_commandWithArgs_passesArgsProperly() {
        AtomicBoolean called = new AtomicBoolean(false);
        handler.register("/greet", (c, args) -> {
            assertThat(args).isEqualTo("world");
            called.set(true);
        });

        handler.handle("/greet world");

        assertThat(called.get()).isTrue();
    }

    @Test
    void handle_isCaseInsensitive() {
        boolean result = handler.handle("/HELP");
        assertThat(result).isTrue();
    }

    // -------------------------------------------------------------------------
    // Built-in commands
    // -------------------------------------------------------------------------

    @Test
    void help_printsAvailableCommands() {
        handler.handle("/help");
        String out = output();
        assertThat(out)
            .contains("/help")
            .contains("/clear")
            .contains("/status")
            .contains("/session")
            .contains("/model")
            .contains("/exit");
    }

    @Test
    void clear_clearsConversationMessages() {
        handler.handle("/clear");

        verify(ctx).clearMessages();
        assertThat(output()).contains("cleared");
    }

    @Test
    void model_printsCurrentModel() {
        when(config.getModel()).thenReturn("claude-sonnet-4-6");

        handler.handle("/model");

        assertThat(output()).contains("claude-sonnet-4-6");
    }

    @Test
    void status_showsMessageCountAndToolCount() {
        when(ctx.getMessageCount()).thenReturn(5);
        when(registry.getAllTools()).thenReturn(new ArrayList<>());
        when(session.getSessionId()).thenReturn("abc12345-0000-0000-0000-000000000000");

        handler.handle("/status");

        assertThat(output()).contains("5").contains("0");
    }

    @Test
    void session_showsSessionMetadata() {
        SessionMeta meta = SessionMeta.builder()
            .sessionId("test-session-id-1234")
            .title("Test Session")
            .cwd("/tmp/project")
            .model("claude-sonnet-4-6")
            .messageCount(3)
            .build();
        when(session.getMeta()).thenReturn(meta);

        handler.handle("/session");

        String out = output();
        assertThat(out)
            .contains("test-session-id-1234")
            .contains("Test Session")
            .contains("/tmp/project")
            .contains("claude-sonnet-4-6");
    }

    @Test
    void exit_returnsTrue() {
        // /exit and /quit are no-ops in handler (Repl loop handles them)
        assertThat(handler.handle("/exit")).isTrue();
        assertThat(handler.handle("/quit")).isTrue();
    }

    // -------------------------------------------------------------------------
    // register() extensibility
    // -------------------------------------------------------------------------

    @Test
    void register_withoutSlashPrefix_normalizesToSlash() {
        AtomicBoolean called = new AtomicBoolean(false);
        handler.register("custom", (c, args) -> called.set(true));

        handler.handle("/custom");

        assertThat(called.get()).isTrue();
    }

    @Test
    void register_withSlashPrefix_works() {
        AtomicBoolean called = new AtomicBoolean(false);
        handler.register("/custom", (c, args) -> called.set(true));

        handler.handle("/custom");

        assertThat(called.get()).isTrue();
    }

    @Test
    void getCommands_returnsAllBuiltinsAndCustom() {
        handler.register("/extra", (c, args) -> {});

        var commands = handler.getCommands();

        assertThat(commands).containsKeys("/help", "/clear", "/status", "/session",
            "/model", "/exit", "/quit", "/extra");
    }

    @Test
    void getCommands_returnsUnmodifiableMap() {
        assertThatThrownBy(() -> handler.getCommands().put("/hack", (c, a) -> {}))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    // -------------------------------------------------------------------------

    private String output() {
        return outputCapture.toString();
    }
}
