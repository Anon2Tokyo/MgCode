package com.anon.mygocode;

import com.anon.mygocode.budget.BudgetManager;
import com.anon.mygocode.budget.BudgetPolicy;
import com.anon.mygocode.budget.CircuitBreakerKeyScope;
import com.anon.mygocode.budget.DefaultBudgetManager;
import com.anon.mygocode.budget.FileBudgetRepository;
import com.anon.mygocode.budget.InMemoryIdempotencyStore;
import com.anon.mygocode.budget.PricingResolver;
import com.anon.mygocode.cli.CliOptions;
import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.config.ConfigLoader;
import com.anon.mygocode.context.SystemPromptBuilder;
import com.anon.mygocode.engine.AgentLoop;
import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.llm.LLMClient;
import com.anon.mygocode.llm.provider.AnthropicLLMClient;
import com.anon.mygocode.llm.provider.OpenAiLLMClient;
import com.anon.mygocode.mcp.McpManager;
import com.anon.mygocode.memory.MemoryService;
import com.anon.mygocode.permissions.DefaultPermissionChecker;
import com.anon.mygocode.session.SessionStore;
import com.anon.mygocode.skills.LoadSkillTool;
import com.anon.mygocode.skills.SkillLoader;
import com.anon.mygocode.skills.SkillRegistry;
import com.anon.mygocode.terminal.AnsiRenderer;
import com.anon.mygocode.terminal.Repl;
import com.anon.mygocode.tools.ToolRegistry;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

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

        // 2. Built-in tools
        ToolRegistry registry = ToolRegistry.createDefault();

        // 3. MCP — discover tools from configured external servers
        McpManager mcpManager = new McpManager(config.getMcpServers());
        mcpManager.discoverAndRegister(registry);
        Runtime.getRuntime().addShutdownHook(new Thread(mcpManager::close));

        // 4. Skills — progressive disclosure: index in system prompt, full body loaded on demand
        Path cwd  = Path.of(System.getProperty("user.dir"));
        Path home = Path.of(System.getProperty("user.home"));
        SkillLoader skillLoader = new SkillLoader();
        SkillRegistry skillRegistry = new SkillRegistry(skillLoader);
        skillRegistry.registerAll(skillLoader.loadAll(cwd, home));

        // 5. Memory (KAIROS) — load MEMORY.md index
        MemoryService memory = new MemoryService(config.getMemoryDir());
        String memoryIndex = null;
        try {
            memory.ensureDirectories();
            memoryIndex = memory.loadMemoryIndex();
        } catch (IOException e) {
            renderer.printSystem("Warning: could not load memory — " + e.getMessage());
        }

        // 6. Build system prompt via SystemPromptBuilder
        SystemPromptBuilder promptBuilder = new SystemPromptBuilder(config).withMemory(memoryIndex);
        if (!skillRegistry.isEmpty()) {
            promptBuilder.withSkillIndex(skillRegistry.buildIndex());
        }

        // 7. Wire remaining components (ctx needs the final system prompt)
        LLMClient llmClient = createLLMClient(config);
        DefaultPermissionChecker permissions = new DefaultPermissionChecker();
        ConversationContext ctx = new ConversationContext(config, promptBuilder.build());

        // 8. LoadSkillTool registered after ctx exists (needs ctx reference)
        if (!skillRegistry.isEmpty()) {
            registry.register(new LoadSkillTool(skillRegistry, () -> ctx));
        }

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
        ctx.setSessionId(session.getSessionId());

        // 4. Create AgentLoop
        CircuitBreakerKeyScope breakerScope = parseBreakerScope(config.getBudgetCircuitBreakerKeyScope());
        BudgetPolicy budgetPolicy = new BudgetPolicy(
                config.isBudgetEnabled(),
                config.isBudgetHardLimit(),
                config.getBudgetWarningThreshold(),
                config.getBudgetBackpressureThreshold(),
                config.getBudgetMaxBackpressureDelayMs(),
                config.getTaskBudgetTokens(),
                config.getSessionBudgetTokens(),
                config.getAgentBudgetTokens(),
                config.isBudgetCircuitBreakerEnabled(),
                breakerScope,
                config.getBudgetCircuitBreakerFailureThreshold(),
                config.getBudgetCircuitBreakerResetTimeoutMs(),
                config.getBudgetCircuitBreakerHalfOpenRequests()
        );
        BudgetManager budgetManager = new DefaultBudgetManager(
                budgetPolicy,
                new FileBudgetRepository(session.getSessionDir().resolve("budget-state.json")),
                new InMemoryIdempotencyStore(),
                PricingResolver.fromConfig(config)
        );
        AgentLoop loop = new AgentLoop(llmClient, registry, permissions, budgetManager);

        // 5. Start REPL
        try {
            new Repl(loop, ctx, permissions, registry, config, session, memory, budgetManager).start();
        } catch (IOException e) {
            renderer.printError("REPL error: " + e.getMessage());
            System.exit(1);
        }
    }

    private LLMClient createLLMClient(AppConfig config) {
        if ("anthropic".equals(config.getProvider())) {
            return new AnthropicLLMClient(config);
        } else {
            return new OpenAiLLMClient(config);
        }
    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    private CircuitBreakerKeyScope parseBreakerScope(String raw) {
        if (raw == null || raw.isBlank()) {
            return CircuitBreakerKeyScope.SESSION;
        }
        try {
            return CircuitBreakerKeyScope.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return CircuitBreakerKeyScope.SESSION;
        }
    }
}
