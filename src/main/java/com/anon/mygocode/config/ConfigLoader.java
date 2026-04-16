package com.anon.mygocode.config;

import com.anon.mygocode.llm.ModelRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
            if (yaml.containsKey("provider"))   builder.provider((String) yaml.get("provider"));
            if (yaml.containsKey("api_key"))    builder.apiKey((String) yaml.get("api_key"));
            if (yaml.containsKey("model"))      builder.model((String) yaml.get("model"));
            if (yaml.containsKey("base_url"))   builder.baseUrl((String) yaml.get("base_url"));
            if (yaml.containsKey("max_tokens")) builder.maxTokens((Integer) yaml.get("max_tokens"));
        } catch (IOException e) {
            System.err.println("Warning: failed to read config file " + configPath + ": " + e.getMessage());
        }
    }

    private Path globalConfigPath() {
        return Path.of(System.getProperty("user.home"), ".config", "mygocode", "config.yaml");
    }

    private Path projectConfigPath() {
        return Path.of(System.getProperty("user.dir"), ".mygocode.yaml");
    }
}
