package com.anon.mygocode;

import com.anon.mygocode.cli.CliOptions;
import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.config.ConfigLoader;
import com.anon.mygocode.engine.AgentLoop;
import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.llm.provider.AnthropicLLMClient;
import com.anon.mygocode.llm.LLMClient;
import com.anon.mygocode.llm.provider.OpenAiLLMClient;
import com.anon.mygocode.permissions.DefaultPermissionChecker;
import com.anon.mygocode.session.SessionStore;
import com.anon.mygocode.terminal.AnsiRenderer;
import com.anon.mygocode.terminal.Repl;
import com.anon.mygocode.tools.ToolRegistry;
import picocli.CommandLine;

import java.io.IOException;

/**
 * mygo-code — Java AI Agent CLI
 * Entry point: parses CLI args, wires all components, and starts the REPL.
 */
@CommandLine.Command(
        name = "mygocode",
        mixinStandardHelpOptions = true,
        version = "1.0-SNAPSHOT",
        description = "Interactive AI agent for software engineering tasks"
)
public class Main implements Runnable {

    @CommandLine.Mixin
    private CliOptions options;

    @Override
    public void run() {
        AnsiRenderer renderer = new AnsiRenderer();

        // 1. Load configuration (CLI > ENV > YAML > defaults)
        AppConfig config = new ConfigLoader().load(
                options.model,
                options.apiKey,
                options.provider,
                options.maxTokens
        );

        if (options.noCompact) {
            config.setAutoCompact(false);
        }

        // Validate API key
        if (config.getApiKey() == null || config.getApiKey().isBlank()) {
            renderer.printError("No API key configured. " +
                    "Set ANTHROPIC_API_KEY environment variable or use --api-key.");
            System.exit(1);
        }

        // 2. Wire core components
        LLMClient llmClient = craeteLLMClient(config);
        ToolRegistry registry = ToolRegistry.createDefault();
        DefaultPermissionChecker permissions = new DefaultPermissionChecker();
        ConversationContext ctx = new ConversationContext(config, buildSystemPrompt(config));

        // 3. Create or resume session
        SessionStore session;
        try {
            if (options.resumeSessionId != null) {
                session = SessionStore.load(
                        config.getSessionDir(),
                        System.getProperty("user.dir"),
                        options.resumeSessionId);
                // Restore conversation from session
                session.loadMessages().forEach(ctx::addMessage);
                renderer.printSystem("Resumed session: " + options.resumeSessionId.substring(0, 8));
            } else {
                session = SessionStore.create(
                        config.getSessionDir(),
                        System.getProperty("user.dir"),
                        config.getModel());
            }
        } catch (IOException e) {
            renderer.printError("Failed to initialize session: " + e.getMessage());
            System.exit(1);
            return;
        }

        // 4. Create AgentLoop
        AgentLoop loop = new AgentLoop(llmClient, registry, permissions);

        // 5. Start REPL
        try {
            new Repl(loop, ctx, permissions, registry, config, session).start();
        } catch (IOException e) {
            renderer.printError("REPL error: " + e.getMessage());
            System.exit(1);
        }
    }

    private LLMClient craeteLLMClient(AppConfig config) {
        if (config.getProvider().equals("anthropic")) {
            return new AnthropicLLMClient(config);
        } else {
            return new OpenAiLLMClient(config);
        }
    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    private static String buildSystemPrompt(AppConfig config) {
        return """
                You are mygo-code, an expert AI coding assistant.
                You have access to tools for reading files, searching code, editing files, and running shell commands.
                Work directory: %s
                Model: %s

                Guidelines:
                - Be concise and precise
                - When modifying code, prefer targeted edits over full rewrites
                - Always verify changes by reading files before and after editing
                - For shell commands, prefer safe, non-destructive operations
                """.formatted(
                System.getProperty("user.dir"),
                config.getModel()
        );
    }
}
