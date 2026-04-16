package com.anon.mygocode.terminal;

import com.anon.mygocode.budget.BudgetManager;
import com.anon.mygocode.budget.BudgetMetricsSnapshot;
import com.anon.mygocode.budget.BudgetSnapshot;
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
import org.jline.reader.impl.history.DefaultHistory;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;
import java.nio.file.Paths;

/**
 * Interactive REPL (Read-Eval-Print Loop) for mygo-code.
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
    private final BudgetManager budgetManager;

    public Repl(
            AgentLoop loop,
            ConversationContext ctx,
            DefaultPermissionChecker permissions,
            ToolRegistry registry,
            AppConfig config,
            SessionStore session,
            MemoryService memoryService,
            BudgetManager budgetManager) {
        this.loop = loop;
        this.ctx = ctx;
        this.permissions = permissions;
        this.registry = registry;
        this.config = config;
        this.session = session;
        this.renderer = new AnsiRenderer();
        this.memoryService = memoryService;
        this.budgetManager = budgetManager;
    }

    public void start() throws IOException {
        Terminal terminal = TerminalBuilder.builder().system(true).build();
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
                loop.abort();
                renderer.printSystem("^C (type /exit to quit)");
                continue;
            } catch (EndOfFileException e) {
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
            case "/budget" -> printBudgetStatus(args);
            default -> renderer.printError("Unknown command: " + command + " (type /help for commands)");
        }
    }

    private void handleUserMessage(String userInput) {
        UserMessage userMsg = UserMessage.from(userInput);
        ctx.addMessage(userMsg);
        try {
            session.appendMessage(userMsg);
        } catch (IOException e) {
            renderer.printError("Failed to save message: " + e.getMessage());
        }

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

        if (!ctx.getMessages().isEmpty()) {
            var lastMsg = ctx.getMessages().get(ctx.getMessages().size() - 1);
            try {
                session.appendMessage(lastMsg);
            } catch (IOException e) {
                renderer.printError("Failed to save response: " + e.getMessage());
            }
        }
    }

    private String buildPrompt() {
        return AnsiRenderer.GREEN + AnsiRenderer.BOLD + "> " + AnsiRenderer.RESET;
    }

    private void printWelcomeBanner() {
        renderer.printSystem(AnsiRenderer.CYAN + AnsiRenderer.BOLD +
                "mygo-code" + AnsiRenderer.RESET + " - AI coding assistant");
        renderer.printSystem("Model: " + config.getModel() +
                " | Session: " + session.getSessionId().substring(0, 8));
        renderer.printSystem("Type /help for commands, /exit to quit.");
        renderer.println();
    }

    private void printHelp() {
        renderer.printSystem(AnsiRenderer.BOLD + "Available commands:" + AnsiRenderer.RESET);
        renderer.printSystem("  /help      - show this help");
        renderer.printSystem("  /clear     - clear conversation history");
        renderer.printSystem("  /status    - show session status");
        renderer.printSystem("  /session   - show session details");
        renderer.printSystem("  /model     - show current model");
        renderer.printSystem("  /memory    - show memory index");
        renderer.printSystem("  /remember  - save a note to daily log");
        renderer.printSystem("  /budget    - show current-session budget snapshot and metrics");
        renderer.printSystem("  /budget all- show workspace cumulative budget snapshot and metrics");
        renderer.printSystem("  /exit      - exit mygo-code");
        renderer.printSystem("  /quit      - exit mygo-code");
    }

    private void printStatus() {
        renderer.printSystem("Messages: " + ctx.getMessageCount());
        renderer.printSystem("Tools:    " + registry.getAllTools().size() + " registered");
        renderer.printSystem("Session:  " + session.getSessionId().substring(0, 8));
        BudgetSnapshot snapshot = budgetManager.snapshotBySession(session.getSessionId());
        renderer.printSystem(String.format("Budget:   %d / %d tokens",
                snapshot.sessionUsedTokens(), snapshot.sessionLimitTokens()));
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

    private void printBudgetStatus(String args) {
        try {
            String sessionId = session.getSessionId();
            boolean allSessions = "all".equalsIgnoreCase(args == null ? "" : args.strip());
            BudgetSnapshot snapshot = budgetManager.snapshotBySession(allSessions ? null : sessionId);
            BudgetSnapshot workspaceSnapshot = allSessions
                    ? snapshot
                    : budgetManager.snapshotBySession(null);
            BudgetMetricsSnapshot metrics = budgetManager.metrics();

            renderer.printSystem(AnsiRenderer.BOLD + "Budget Snapshot" + AnsiRenderer.RESET);
            renderer.printSystem("Scope: " + (allSessions ? "workspace (all sessions)" : "current session"));
            renderer.printSystem(String.format("Session used: %d / %d tokens",
                    snapshot.sessionUsedTokens(), snapshot.sessionLimitTokens()));
            renderer.printSystem(String.format("Task used:    %d / %d tokens",
                    snapshot.taskUsedTokens(), snapshot.taskLimitTokens()));
            renderer.printSystem(String.format("Agent used:   %d / %d tokens",
                    snapshot.agentUsedTokens(), snapshot.agentLimitTokens()));
            renderer.printSystem(String.format("Input tokens: %d", snapshot.inputTokensUsed()));
            renderer.printSystem(String.format("Output tokens:%d", snapshot.outputTokensUsed()));
            renderer.printSystem(String.format("Input cost:   $%.6f", snapshot.inputCostUsd()));
            renderer.printSystem(String.format("Output cost:  $%.6f", snapshot.outputCostUsd()));
            renderer.printSystem(String.format("Cost(actual): $%.6f", snapshot.actualCostUsd()));
            renderer.printSystem("Pricing source: " +
                    (snapshot.pricingSource() == null ? "n/a" : snapshot.pricingSource()));
            if (!allSessions
                    && snapshot.sessionUsedTokens() == 0
                    && workspaceSnapshot.sessionUsedTokens() > 0) {
                renderer.printSystem("Tip: you started a new session, so current-session budget is 0.");
                renderer.printSystem("Use `/budget all` to view cumulative workspace budget, or restart with `--resume <sessionId>`.");
            }

            renderer.printSystem(AnsiRenderer.BOLD + "Budget Metrics" + AnsiRenderer.RESET);
            renderer.printSystem(String.format(
                    "preflight=%d exceeded=%d blocks=%d delays=%d circuit_open=%d",
                    metrics.preflightRequests(),
                    metrics.budgetExceededTotal(),
                    metrics.blockDecisionsTotal(),
                    metrics.delayDecisionsTotal(),
                    metrics.circuitOpenRejectionsTotal()
            ));
            renderer.printSystem(String.format(
                    "delay(samples=%d total_ms=%d max_ms=%d) exceeded_rate=%.2f%%",
                    metrics.backpressureDelaySamples(),
                    metrics.backpressureDelayTotalMs(),
                    metrics.backpressureDelayMaxMs(),
                    metrics.exceededRate() * 100.0
            ));
            renderer.printSystem(String.format(
                    "tokens(in=%d out=%d total=%d) cost(in=$%.6f out=$%.6f total=$%.6f)",
                    metrics.inputTokensRecorded(),
                    metrics.outputTokensRecorded(),
                    metrics.totalTokensRecorded(),
                    metrics.inputCostUsd(),
                    metrics.outputCostUsd(),
                    metrics.totalCostUsd()
            ));
            renderer.printSystem("pricing_source=" +
                    (metrics.lastPricingSource() == null ? "n/a" : metrics.lastPricingSource()) +
                    " fallback_uses=" + metrics.fallbackPricingUses());
        } catch (Exception e) {
            renderer.printError("Failed to read budget status: " + e.getMessage());
        }
    }
}
