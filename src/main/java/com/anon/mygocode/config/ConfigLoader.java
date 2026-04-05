package com.anon.mygocode.config;

import com.anon.mygocode.llm.ModelRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Loads AppConfig from three sources in priority order:
 * 1. CLI arguments (highest)
 * 2. Environment variables (MYGOCODE_* or ANTHROPIC_API_KEY)
 * 3. YAML config files (lowest)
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

        // Layer 3: YAML files (lowest priority)
        applyYamlConfig(builder, globalConfigPath());
        applyYamlConfig(builder, projectConfigPath());

        // Layer 2: Environment variables
        applyEnvVars(builder);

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

    private void applyEnvVars(AppConfig.AppConfigBuilder builder) {
        String apiKey = System.getenv("ANTHROPIC_API_KEY");
        if (apiKey == null) apiKey = System.getenv("MYGOCODE_API_KEY");
        if (apiKey != null) builder.apiKey(apiKey);

        String model = System.getenv("MYGOCODE_MODEL");
        if (model != null) builder.model(ModelRegistry.resolve(model));

        String provider = System.getenv("MYGOCODE_PROVIDER");
        if (provider != null) builder.provider(provider);

        String baseUrl = System.getenv("OPENAI_BASE_URL");
        if (baseUrl == null) baseUrl = System.getenv("MYGOCODE_BASE_URL");
        if (baseUrl != null) builder.baseUrl(baseUrl);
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
