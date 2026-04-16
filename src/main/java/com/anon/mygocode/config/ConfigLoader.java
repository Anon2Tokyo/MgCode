package com.anon.mygocode.config;

import com.anon.mygocode.llm.ModelRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads AppConfig from three sources in priority order:
 * 1. CLI arguments (highest)
 * 2. YAML config files (lowest)
 *    - ~/.config/mygocode/config.yaml (global)
 *    - .mygocode.yaml (project-local)
 */
public class ConfigLoader {

    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(new YAMLFactory());

    /**
     * Loads configuration by merging all sources.
     * @param cliModel    model from CLI (null if not provided)
     * @param cliApiKey   API key from CLI (null if not provided)
     * @param cliProvider provider from CLI (null if not provided)
     * @param cliMaxTokens max tokens from CLI (null if not provided)
     */
    public AppConfig load(String cliModel, String cliApiKey, String cliProvider, Integer cliMaxTokens) {
        AppConfig.AppConfigBuilder builder = AppConfig.builder();

        // Layer 2: YAML files (lowest priority)
        List<McpServerConfig> mcpServers = new ArrayList<>();
        mcpServers.addAll(loadMcpServers(globalConfigPath()));
        mcpServers.addAll(loadMcpServers(projectConfigPath()));
        builder.mcpServers(mcpServers);

        applyYamlConfig(builder, globalConfigPath());
        applyYamlConfig(builder, projectConfigPath());

        // Layer 1: CLI arguments (highest priority)
        if (cliProvider != null) builder.provider(cliProvider);
        if (cliApiKey != null)   builder.apiKey(cliApiKey);
        if (cliMaxTokens != null) builder.maxTokens(cliMaxTokens);
        if (cliModel != null) {
            builder.model(ModelRegistry.resolve(cliModel));
        }

        AppConfig config = builder.build();

        // Resolve model alias if not already done
        config.setModel(ModelRegistry.resolve(config.getModel()));

        return config;
    }

    @SuppressWarnings("unchecked")
    private List<McpServerConfig> loadMcpServers(Path configPath) {
        if (!Files.exists(configPath)) return List.of();
        try {
            JsonNode root = YAML_MAPPER.readTree(configPath.toFile());
            JsonNode serversNode = root.get("mcp_servers");
            
            if (serversNode == null || !serversNode.isArray()) return List.of();

            return YAML_MAPPER.convertValue(serversNode, 
                YAML_MAPPER.getTypeFactory().constructCollectionType(List.class, McpServerConfig.class));
        } catch (IOException e) {
            System.err.println("Warning: failed to read MCP config from " + configPath + ": " + e.getMessage());
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private void applyYamlConfig(AppConfig.AppConfigBuilder builder, Path configPath) {
        if (!Files.exists(configPath)) return;
        try {
            Map<String, Object> yaml = YAML_MAPPER.readValue(configPath.toFile(), Map.class);
            if (yaml.containsKey("provider"))   builder.provider(asString(yaml.get("provider")));
            if (yaml.containsKey("api_key"))    builder.apiKey(asString(yaml.get("api_key")));
            if (yaml.containsKey("model"))      builder.model(asString(yaml.get("model")));
            if (yaml.containsKey("base_url"))   builder.baseUrl(asString(yaml.get("base_url")));
            if (yaml.containsKey("max_tokens")) builder.maxTokens(asInt(yaml.get("max_tokens"), 8192));

            if (yaml.containsKey("memory_dir")) builder.memoryDir(expandPath(asString(yaml.get("memory_dir"))));
            if (yaml.containsKey("session_dir")) builder.sessionDir(expandPath(asString(yaml.get("session_dir"))));
            if (yaml.containsKey("auto_compact")) builder.autoCompact(asBoolean(yaml.get("auto_compact"), true));
            if (yaml.containsKey("compact_threshold_tokens")) {
                builder.compactThresholdTokens(asInt(yaml.get("compact_threshold_tokens"), 100000));
            }

            if (yaml.containsKey("budget_enabled")) builder.budgetEnabled(asBoolean(yaml.get("budget_enabled"), true));
            if (yaml.containsKey("budget_hard_limit")) builder.budgetHardLimit(asBoolean(yaml.get("budget_hard_limit"), false));
            if (yaml.containsKey("task_budget_tokens")) builder.taskBudgetTokens(asLong(yaml.get("task_budget_tokens"), 10_000));
            if (yaml.containsKey("session_budget_tokens")) builder.sessionBudgetTokens(asLong(yaml.get("session_budget_tokens"), 50_000));
            if (yaml.containsKey("agent_budget_tokens")) builder.agentBudgetTokens(asLong(yaml.get("agent_budget_tokens"), 10_000));
            if (yaml.containsKey("budget_warning_threshold")) {
                builder.budgetWarningThreshold(asDouble(yaml.get("budget_warning_threshold"), 0.8));
            }
            if (yaml.containsKey("budget_backpressure_threshold")) {
                builder.budgetBackpressureThreshold(asDouble(yaml.get("budget_backpressure_threshold"), 0.8));
            }
            if (yaml.containsKey("budget_max_backpressure_delay_ms")) {
                builder.budgetMaxBackpressureDelayMs(asInt(yaml.get("budget_max_backpressure_delay_ms"), 5_000));
            }
            if (yaml.containsKey("budget_circuit_breaker_enabled")) {
                builder.budgetCircuitBreakerEnabled(asBoolean(yaml.get("budget_circuit_breaker_enabled"), true));
            }
            if (yaml.containsKey("budget_circuit_breaker_key_scope")) {
                builder.budgetCircuitBreakerKeyScope(asString(yaml.get("budget_circuit_breaker_key_scope")));
            }
            if (yaml.containsKey("budget_circuit_breaker_failure_threshold")) {
                builder.budgetCircuitBreakerFailureThreshold(
                        asInt(yaml.get("budget_circuit_breaker_failure_threshold"), 5));
            }
            if (yaml.containsKey("budget_circuit_breaker_reset_timeout_ms")) {
                builder.budgetCircuitBreakerResetTimeoutMs(
                        asLong(yaml.get("budget_circuit_breaker_reset_timeout_ms"), 300_000));
            }
            if (yaml.containsKey("budget_circuit_breaker_half_open_requests")) {
                builder.budgetCircuitBreakerHalfOpenRequests(
                        asInt(yaml.get("budget_circuit_breaker_half_open_requests"), 3));
            }

            applyPricingConfig(builder, yaml.get("pricing"));
        } catch (IOException e) {
            System.err.println("Warning: failed to read config file " + configPath + ": " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private void applyPricingConfig(AppConfig.AppConfigBuilder builder, Object pricingObj) {
        if (!(pricingObj instanceof Map<?, ?> pricingMap)) {
            return;
        }

        Object defaultsObj = pricingMap.get("defaults");
        if (defaultsObj instanceof Map<?, ?> defaults) {
            if (defaults.containsKey("combined_per_1k")) {
                builder.pricingDefaultCombinedPer1k(asDouble(defaults.get("combined_per_1k"), 0.005));
            }
            if (defaults.containsKey("input_per_1k")) {
                builder.pricingDefaultInputPer1k(asDouble(defaults.get("input_per_1k"), 0.003));
            }
            if (defaults.containsKey("output_per_1k")) {
                builder.pricingDefaultOutputPer1k(asDouble(defaults.get("output_per_1k"), 0.015));
            }
        }

        Map<String, Map<String, PricingEntry>> pricingModels = new HashMap<>();
        Object modelsObj = pricingMap.get("models");
        if (modelsObj instanceof Map<?, ?> providers) {
            for (Map.Entry<?, ?> providerEntry : providers.entrySet()) {
                String provider = asString(providerEntry.getKey());
                if (provider == null || provider.isBlank()) continue;
                if (!(providerEntry.getValue() instanceof Map<?, ?> models)) continue;

                Map<String, PricingEntry> modelPricing = new HashMap<>();
                for (Map.Entry<?, ?> modelEntry : models.entrySet()) {
                    String model = asString(modelEntry.getKey());
                    if (model == null || model.isBlank()) continue;
                    if (!(modelEntry.getValue() instanceof Map<?, ?> priceMap)) continue;

                    double input = asDouble(priceMap.get("input_per_1k"), -1);
                    double output = asDouble(priceMap.get("output_per_1k"), -1);
                    if (input > 0 && output > 0) {
                        modelPricing.put(model, new PricingEntry(input, output));
                    }
                }
                if (!modelPricing.isEmpty()) {
                    pricingModels.put(provider, modelPricing);
                }
            }
        }
        if (!pricingModels.isEmpty()) {
            builder.pricingModels(pricingModels);
        }
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private int asInt(Object value, int defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private long asLong(Object value, long defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private double asDouble(Object value, double defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private boolean asBoolean(Object value, boolean defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Boolean b) return b;
        return Boolean.parseBoolean(String.valueOf(value).trim());
    }

    private Path expandPath(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String expanded = path.replace("~", System.getProperty("user.home"));
        return Path.of(expanded);
    }

    private Path globalConfigPath() {
        return Path.of(System.getProperty("user.home"), ".config", "mygocode", "config.yaml");
    }

    private Path projectConfigPath() {
        return Path.of(System.getProperty("user.dir"), ".mygocode.yaml");
    }
}
