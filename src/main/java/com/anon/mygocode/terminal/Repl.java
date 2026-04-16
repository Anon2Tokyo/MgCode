package com.anon.mygocode.terminal;

import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.engine.AgentEventListener;
import com.anon.mygocode.engine.AgentLoop;
import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.memory.MemoryService;
import com.anon.mygocode.permissions.DefaultPermissionChecker;
import com.anon.mygocode.session.SessionStore;
import com.anon.mygocode.tools.ToolRegistry;
import dev.langchain4j.data.message.UserMessage;
import org.jline.reader.EndOfFileException;
import org.jline.reader.History;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.reader.impl.DefaultHighlighter;
import org.jline.reader.impl.history.DefaultHistory;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;
import java.nio.file.Paths;

/**
 * Interactive REPL (Read-Eval-Print Loop) for mygo-code.
 *
 * Uses JLine3 for line editing, persistent history, and Ctrl+C/D handling.
 * Routes user input to either AgentLoop (normal queries) or slash commands.
 */
public class Repl {

    private final AgentLoop loop;
    private final ConversationContext ctx;
    private final DefaultPermissionChecker permissions;
    private final ToolRegistry registry;
    private final AppConfig config;
    private final SessionStore session;
    private final AnsiRenderer renderer;
    private final MemoryService memoryService;

    public Repl(
            AgentLoop loop,
            ConversationContext ctx,
            DefaultPermissionChecker permissions,
            ToolRegistry registry,
            AppConfig config,
            SessionStore session,
            MemoryService memoryService) {
        this.loop = loop;
        this.ctx = ctx;
        this.permissions = permissions;
        this.registry = registry;
        this.config = config;
        this.session = session;
        this.renderer = new AnsiRenderer();
        this.memoryService = memoryService;
    }

    /**
     * Starts the interactive REPL. Blocks until the user exits.
     */
    public void start() throws IOException {
        Terminal terminal = TerminalBuilder.builder()
                .system(true)
                .build();

        History history = new DefaultHistory();

        LineReader reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .history(history)
                .variable(LineReader.HISTORY_FILE,
                        Paths.get(System.getProperty("user.home"), ".mygocode", "history"))
                .build();

        printWelcomeBanner();

        while (true) {
            String line;
            try {
                line = reader.readLine(buildPrompt());
            } catch (UserInterruptException e) {
                // Ctrl+C: abort current operation or show hint
                loop.abort();
                renderer.printSystem("^C (type /exit to quit)");
                continue;
            } catch (EndOfFileException e) {
                // Ctrl+D: exit gracefully
                break;
            }

            if (line == null) break;
            line = line.strip();
            if (line.isEmpty()) continue;

            if (line.equals("/exit") || line.equals("/quit")) {
                break;
            }

            if (line.startsWith("/")) {
                handleSlashCommand(line);
            } else {
                handleUserMessage(line);
            }
        }

        renderer.printSystem("\nGoodbye!");
    }

    // -------------------------------------------------------------------------
    // Slash command handler
    // -------------------------------------------------------------------------

    private void handleSlashCommand(String line) {
        String[] parts = line.split("\\s+", 2);
        String command = parts[0].toLowerCase();
        String args = parts.length > 1 ? parts[1] : "";

        switch (command) {
            case "/help" -> printHelp();
            case "/clear" -> {
                ctx.clearMessages();
                renderer.printSystem("Conversation cleared.");
            }
            case "/status" -> printStatus();
            case "/session" -> printSessionInfo();
            case "/model" -> renderer.printSystem("Model: " + config.getModel());
            case "/remember" -> handleRemember(args);
            case "/memory" -> handleMemory();
            default -> renderer.printError("Unknown command: " + command + " (type /help for commands)");
        }
    }

    // -------------------------------------------------------------------------
    // Agent message handler
    // -------------------------------------------------------------------------

    private void handleUserMessage(String userInput) {
        // Add user message to context and session
        UserMessage userMsg = UserMessage.from(userInput);
        ctx.addMessage(userMsg);
        try {
            session.appendMessage(userMsg);
        } catch (IOException e) {
            renderer.printError("Failed to save message: " + e.getMessage());
        }

        // Create event listener that connects AgentLoop events to AnsiRenderer
        AgentEventListener listener = new AgentEventListener() {
            @Override
            public void onToken(String token) {
                renderer.appendToken(token);
            }

            @Override
            public void onToolCall(String toolName, String inputJson) {
                renderer.flush();
                renderer.printToolCall(toolName, inputJson);
            }

            @Override
            public void onToolExecuting(String toolName, String activityDescription) {
                renderer.printSystem("  " + activityDescription);
            }

            @Override
            public void onToolResult(String toolName, String resultSummary, boolean success) {
                renderer.printToolResult(toolName, resultSummary, success);
            }

            @Override
            public void onError(String message) {
                renderer.printError(message);
            }

            @Override
            public void onComplete() {
                renderer.flush();
                renderer.println();
            }
        };

        // Run the agent loop (blocks until model stops calling tools)
        try (SpinnerManager spinner = new SpinnerManager("Thinking...")) {
            loop.run(ctx, new AgentEventListener() {
                private boolean spinnerStopped = false;

                private void stopSpinnerOnce() {
                    if (!spinnerStopped) {
                        spinner.stop();
                        spinnerStopped = true;
                    }
                }

                @Override
                public void onToken(String token) {
                    stopSpinnerOnce();
                    listener.onToken(token);
                }

                @Override
                public void onToolCall(String toolName, String inputJson) {
                    stopSpinnerOnce();
                    listener.onToolCall(toolName, inputJson);
                }

                @Override
                public void onToolExecuting(String toolName, String activityDescription) {
                    listener.onToolExecuting(toolName, activityDescription);
                }

                @Override
                public void onToolResult(String toolName, String resultSummary, boolean success) {
                    listener.onToolResult(toolName, resultSummary, success);
                }

                @Override
                public void onError(String message) {
                    stopSpinnerOnce();
                    listener.onError(message);
                }

                @Override
                public void onComplete() {
                    stopSpinnerOnce();
                    listener.onComplete();
                }
            });
        } catch (Exception e) {
            renderer.printError("Agent error: " + e.getMessage());
        }

        // Save AI response to session
        if (!ctx.getMessages().isEmpty()) {
            var lastMsg = ctx.getMessages().get(ctx.getMessages().size() - 1);
            try {
                session.appendMessage(lastMsg);
            } catch (IOException e) {
                renderer.printError("Failed to save response: " + e.getMessage());
            }
        }
    }

    // -------------------------------------------------------------------------
    // UI helpers
    // -------------------------------------------------------------------------

    private String buildPrompt() {
        return AnsiRenderer.GREEN + AnsiRenderer.BOLD + "> " + AnsiRenderer.RESET;
    }

    private void printWelcomeBanner() {
        renderer.printSystem(AnsiRenderer.CYAN + AnsiRenderer.BOLD +
                "mygo-code" + AnsiRenderer.RESET + " — AI coding assistant");
        renderer.printSystem("Model: " + config.getModel() +
                " | Session: " + session.getSessionId().substring(0, 8));
        renderer.printSystem("Type /help for commands, /exit to quit.");
        renderer.println();
    }

    private void printHelp() {
        renderer.printSystem(AnsiRenderer.BOLD + "Available commands:" + AnsiRenderer.RESET);
        renderer.printSystem("  /help      — show this help");
        renderer.printSystem("  /clear     — clear conversation history");
        renderer.printSystem("  /status    — show session status");
        renderer.printSystem("  /session   — show session details");
        renderer.printSystem("  /model     — show current model");
        renderer.printSystem("  /remember  — save a note to daily log");
        renderer.printSystem("  /memory    — show memory index");
        renderer.printSystem("  /exit      — exit mygo-code");
        renderer.printSystem("  /quit      — exit mygo-code");
    }

    private void printStatus() {
        renderer.printSystem("Messages: " + ctx.getMessageCount());
        renderer.printSystem("Tools:    " + registry.getAllTools().size() + " registered");
        renderer.printSystem("Session:  " + session.getSessionId().substring(0, 8));
    }

    private void printSessionInfo() {
        var meta = session.getMeta();
        renderer.printSystem("Session ID:  " + meta.getSessionId());
        renderer.printSystem("Title:       " + meta.getTitle());
        renderer.printSystem("CWD:         " + meta.getCwd());
        renderer.printSystem("Model:       " + meta.getModel());
        renderer.printSystem("Messages:    " + meta.getMessageCount());
        renderer.printSystem("Created:     " + meta.getCreatedAt());
    }

    private void handleRemember(String args) {
        if (args.isBlank()) {
            renderer.printError("Usage: /remember <text>");
            return;
        }
        try {
            memoryService.appendToDailyLog(args);
            renderer.printSystem(AnsiRenderer.DIM + "Memory saved to daily log." + AnsiRenderer.RESET);
        } catch (Exception e) {
            renderer.printError("Failed to save memory: " + e.getMessage());
        }
    }

    private void handleMemory() {
        try {
            String index = memoryService.loadMemoryIndex();
            if (index == null || index.isEmpty()) {
                renderer.printSystem("No memories consolidated yet.");
                return;
            }
            renderer.printSystem(AnsiRenderer.BOLD + "MEMORY.md:" + AnsiRenderer.RESET);
            renderer.printSystem(index);
        } catch (Exception e) {
            renderer.printError("Failed to load memory: " + e.getMessage());
        }
    }
}
