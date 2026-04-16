package com.anon.mygocode.commands;

import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.memory.MemoryService;
import com.anon.mygocode.session.SessionStore;
import com.anon.mygocode.terminal.AnsiRenderer;
import com.anon.mygocode.tools.ToolRegistry;

import java.util.HashMap;
import java.util.Map;

/**
 * Handles slash commands entered in the REPL.
 *
 * Commands are registered as handlers — adding a new command does not touch AgentLoop or Repl.
 */
public class SlashCommandHandler {

    public record CommandContext(
            ConversationContext ctx,
            AppConfig config,
            SessionStore session,
            ToolRegistry registry,
            AnsiRenderer renderer,
            MemoryService memoryService
    ) {}

    @FunctionalInterface
    public interface CommandAction {
        void execute(CommandContext ctx, String args);
    }

    private final Map<String, CommandAction> commands = new HashMap<>();
    private final CommandContext cmdCtx;

    public SlashCommandHandler(CommandContext cmdCtx) {
        this.cmdCtx = cmdCtx;
        registerBuiltins();
    }

    public boolean handle(String line) {
        String[] parts = line.strip().split("\\s+", 2);
        String cmd = parts[0].toLowerCase();
        String args = parts.length > 1 ? parts[1] : "";

        CommandAction action = commands.get(cmd);
        if (action == null) {
            cmdCtx.renderer().printError("Unknown command: " + cmd + "  (type /help)");
            return false;
        }
        action.execute(cmdCtx, args);
        return true;
    }

    public void register(String command, CommandAction action) {
        commands.put(command.startsWith("/") ? command : "/" + command, action);
    }

    public Map<String, CommandAction> getCommands() {
        return Map.copyOf(commands);
    }

    // -------------------------------------------------------------------------

    private void registerBuiltins() {
        register("/help",    (ctx, args) -> printHelp(ctx));
        register("/clear",   (ctx, args) -> {
            ctx.ctx().clearMessages();
            ctx.renderer().printSystem("Conversation cleared.");
        });
        register("/status",  (ctx, args) -> printStatus(ctx));
        register("/session", (ctx, args) -> printSession(ctx));
        register("/model",   (ctx, args) -> ctx.renderer().printSystem("Model: " + ctx.config().getModel()));
        register("/exit",    (ctx, args) -> {}); // handled by Repl loop
        register("/quit",    (ctx, args) -> {}); // handled by Repl loop
        register("/remember", (ctx, args) -> handleRemember(ctx, args));
        register("/memory",  (ctx, args) -> handleMemory(ctx));
    }

    private void printHelp(CommandContext ctx) {
        AnsiRenderer r = ctx.renderer();
        r.printSystem(AnsiRenderer.BOLD + "Commands:" + AnsiRenderer.RESET);
        r.printSystem("  /help    — show this help");
        r.printSystem("  /clear   — clear conversation history");
        r.printSystem("  /status  — show session stats");
        r.printSystem("  /session — show session details");
        r.printSystem("  /model   — show current model");
        r.printSystem("  /exit    — exit");
    }

    private void printStatus(CommandContext ctx) {
        AnsiRenderer r = ctx.renderer();
        r.printSystem("Messages : " + ctx.ctx().getMessageCount());
        r.printSystem("Tools    : " + ctx.registry().getAllTools().size() + " registered");
        r.printSystem("Session  : " + ctx.session().getSessionId().substring(0, 8));
    }

    private void printSession(CommandContext ctx) {
        var meta = ctx.session().getMeta();
        AnsiRenderer r = ctx.renderer();
        r.printSystem("Session ID : " + meta.getSessionId());
        r.printSystem("Title      : " + meta.getTitle());
        r.printSystem("CWD        : " + meta.getCwd());
        r.printSystem("Model      : " + meta.getModel());
        r.printSystem("Messages   : " + meta.getMessageCount());
        r.printSystem("Created    : " + meta.getCreatedAt());
    }

    private void handleRemember(CommandContext ctx, String args) {
        if (args.isBlank()) {
            ctx.renderer().printError("Usage: /remember <text>");
            return;
        }
        try {
            ctx.memoryService().appendToDailyLog(args);
            ctx.renderer().printSystem(AnsiRenderer.DIM + "Memory saved to daily log." + AnsiRenderer.RESET);
        } catch (Exception e) {
            ctx.renderer().printError("Failed to save memory: " + e.getMessage());
        }
    }

    private void handleMemory(CommandContext ctx) {
        try {
            String index = ctx.memoryService().loadMemoryIndex();
            if (index == null || index.isEmpty()) {
                ctx.renderer().printSystem("No memories consolidated yet.");
                return;
            }
            ctx.renderer().printSystem(AnsiRenderer.BOLD + "MEMORY.md:" + AnsiRenderer.RESET);
            ctx.renderer().printSystem(index);
        } catch (Exception e) {
            ctx.renderer().printError("Failed to load memory: " + e.getMessage());
        }
    }
}
