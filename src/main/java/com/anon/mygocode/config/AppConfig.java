package com.anon.mygocode.config;

import lombok.Builder;
import lombok.Data;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Application configuration loaded from CLI args, environment variables, and YAML file.
 * Priority: CLI > ENV > YAML > defaults
 */
@Data
@Builder
public class AppConfig {

    @Builder.Default
    private String provider = "anthropic";

    private String apiKey;
    private String baseUrl;

    @Builder.Default
    private String model = "claude-sonnet-4-6";

    @Builder.Default
    private int maxTokens = 8192;

    @Builder.Default
    private Path memoryDir = Path.of(System.getProperty("user.home"), ".mygocode", "memory");

    @Builder.Default
    private Path sessionDir = Path.of(System.getProperty("user.home"), ".mygocode", "sessions");

    @Builder.Default
    private boolean autoCompact = true;

    @Builder.Default
    private int compactThresholdTokens = 100000;

    @Builder.Default
    private boolean budgetEnabled = true;

    @Builder.Default
    private boolean budgetHardLimit = false;

    @Builder.Default
    private long taskBudgetTokens = 10_000;

    @Builder.Default
    private long sessionBudgetTokens = 50_000;

    @Builder.Default
    private long agentBudgetTokens = 10_000;

    @Builder.Default
    private double budgetWarningThreshold = 0.8;

    @Builder.Default
    private double budgetBackpressureThreshold = 0.8;

    @Builder.Default
    private int budgetMaxBackpressureDelayMs = 5_000;

    @Builder.Default
    private boolean budgetCircuitBreakerEnabled = true;

    @Builder.Default
    private String budgetCircuitBreakerKeyScope = "SESSION";

    @Builder.Default
    private int budgetCircuitBreakerFailureThreshold = 5;

    @Builder.Default
    private long budgetCircuitBreakerResetTimeoutMs = 300_000;

    @Builder.Default
    private int budgetCircuitBreakerHalfOpenRequests = 3;

    /**
     * Pricing fallback and configured model prices (USD per 1K tokens).
     */
    @Builder.Default
    private double pricingDefaultCombinedPer1k = 0.005;

    @Builder.Default
    private double pricingDefaultInputPer1k = 0.003;

    @Builder.Default
    private double pricingDefaultOutputPer1k = 0.015;

    @Builder.Default
    private Map<String, Map<String, PricingEntry>> pricingModels = new HashMap<>();

    /** MCP server connections (optional). Empty list disables MCP entirely. */
    @Builder.Default
    private List<McpServerConfig> mcpServers = new ArrayList<>();
}
