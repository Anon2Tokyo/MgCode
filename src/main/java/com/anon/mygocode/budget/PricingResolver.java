package com.anon.mygocode.budget;

import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.config.PricingEntry;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Resolve pricing by provider + model with fallback strategy.
 */
public class PricingResolver {

    private final double defaultCombinedPer1k;
    private final double defaultInputPer1k;
    private final double defaultOutputPer1k;
    private final Map<String, Map<String, PricingEntry>> pricingModels;

    public PricingResolver(double defaultCombinedPer1k,
                           double defaultInputPer1k,
                           double defaultOutputPer1k,
                           Map<String, Map<String, PricingEntry>> pricingModels) {
        this.defaultCombinedPer1k = defaultCombinedPer1k;
        this.defaultInputPer1k = defaultInputPer1k;
        this.defaultOutputPer1k = defaultOutputPer1k;
        this.pricingModels = normalize(pricingModels);
    }

    public static PricingResolver fromConfig(AppConfig config) {
        return new PricingResolver(
                config.getPricingDefaultCombinedPer1k(),
                config.getPricingDefaultInputPer1k(),
                config.getPricingDefaultOutputPer1k(),
                config.getPricingModels()
        );
    }

    public static PricingResolver defaultResolver() {
        return new PricingResolver(0.005, 0.003, 0.015, Map.of());
    }

    public PriceResolution resolve(String provider, String model) {
        String p = normalizeKey(provider);
        String m = normalizeKey(model);
        if (m != null) {
            if (p != null) {
                PricingEntry exact = lookup(p, m);
                if (exact != null) {
                    return new PriceResolution(exact.inputPer1k(), exact.outputPer1k(), "configured:" + p + "/" + m);
                }
            }
            // fallback by model across providers
            for (var providerEntry : pricingModels.entrySet()) {
                PricingEntry cross = providerEntry.getValue().get(m);
                if (cross != null) {
                    return new PriceResolution(cross.inputPer1k(), cross.outputPer1k(),
                            "configured:" + providerEntry.getKey() + "/" + m);
                }
            }
        }

        if (defaultInputPer1k > 0 && defaultOutputPer1k > 0) {
            return new PriceResolution(defaultInputPer1k, defaultOutputPer1k, "fallback:defaults_split");
        }
        if (defaultCombinedPer1k > 0) {
            return new PriceResolution(defaultCombinedPer1k, defaultCombinedPer1k, "fallback:defaults_combined");
        }
        return new PriceResolution(0.003, 0.015, "fallback:hardcoded");
    }

    private PricingEntry lookup(String provider, String model) {
        Map<String, PricingEntry> models = pricingModels.get(provider);
        if (models == null) return null;
        return models.get(model);
    }

    private Map<String, Map<String, PricingEntry>> normalize(Map<String, Map<String, PricingEntry>> raw) {
        Map<String, Map<String, PricingEntry>> normalized = new HashMap<>();
        if (raw == null) return normalized;
        for (var providerEntry : raw.entrySet()) {
            String provider = normalizeKey(providerEntry.getKey());
            if (provider == null) continue;
            Map<String, PricingEntry> modelMap = new HashMap<>();
            if (providerEntry.getValue() != null) {
                for (var modelEntry : providerEntry.getValue().entrySet()) {
                    String model = normalizeKey(modelEntry.getKey());
                    PricingEntry entry = modelEntry.getValue();
                    if (model != null && entry != null && entry.inputPer1k() > 0 && entry.outputPer1k() > 0) {
                        modelMap.put(model, entry);
                    }
                }
            }
            normalized.put(provider, modelMap);
        }
        return normalized;
    }

    private String normalizeKey(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim().toLowerCase(Locale.ROOT);
    }
}

