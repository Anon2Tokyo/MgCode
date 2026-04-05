package com.anon.mygocode.llm;

import java.util.Map;

/**
 * Model name alias registry.
 * Maps short aliases to full model identifiers.
 */
public final class ModelRegistry {

    private static final Map<String, String> ALIASES = Map.of(
            "sonnet",  "claude-sonnet-4-6",
            "opus",    "claude-opus-4-6",
            "haiku",   "claude-haiku-4-5-20251001",
            "sonnet-3", "claude-3-5-sonnet-20241022",
            "haiku-3",  "claude-3-5-haiku-20241022"
    );

    private ModelRegistry() {}

    /**
     * Resolves a model alias or full name to the canonical model identifier.
     * If the input is already a full model name, returns it unchanged.
     */
    public static String resolve(String modelNameOrAlias) {
        if (modelNameOrAlias == null || modelNameOrAlias.isBlank()) {
            return "claude-sonnet-4-6";
        }
        return ALIASES.getOrDefault(modelNameOrAlias.toLowerCase().trim(), modelNameOrAlias);
    }

    public static boolean isKnownAlias(String name) {
        return ALIASES.containsKey(name.toLowerCase().trim());
    }
}
