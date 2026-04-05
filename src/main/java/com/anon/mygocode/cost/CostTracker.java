package com.anon.mygocode.cost;

import java.util.HashMap;
import java.util.Map;

/**
 * Tracks token usage and API cost across model calls.
 *
 * Pricing (per 1M tokens, USD) — matches cc-mini cost_tracker.py.
 */
public class CostTracker {

    public record Usage(
            long inputTokens,
            long outputTokens,
            long cacheReadTokens,
            long cacheWriteTokens
    ) {
        public static Usage of(long in, long out) {
            return new Usage(in, out, 0, 0);
        }
    }

    private record Pricing(double input, double output, double cacheRead, double cacheWrite) {}

    private static final Map<String, Pricing> PRICING = Map.of(
        "claude-opus-4-6",           new Pricing(15.0,  75.0,  1.50,  18.75),
        "claude-sonnet-4-6",         new Pricing(3.0,   15.0,  0.30,   3.75),
        "claude-sonnet-4-20250514",  new Pricing(3.0,   15.0,  0.30,   3.75),
        "claude-haiku-4-5-20251001", new Pricing(1.0,    5.0,  0.10,   1.25)
    );

    private final Map<String, Long[]> usageByModel = new HashMap<>(); // [in, out, cacheRead, cacheWrite]
    private double totalCostUsd = 0.0;
    private long totalDurationMs = 0;

    public void addUsage(String model, Usage usage, long durationMs) {
        usageByModel.merge(model,
                new Long[]{usage.inputTokens(), usage.outputTokens(),
                           usage.cacheReadTokens(), usage.cacheWriteTokens()},
                (a, b) -> new Long[]{a[0]+b[0], a[1]+b[1], a[2]+b[2], a[3]+b[3]});
        totalCostUsd += calculateCost(model, usage);
        totalDurationMs += durationMs;
    }

    public double getTotalCostUsd() { return totalCostUsd; }

    public String formatSummary() {
        if (usageByModel.isEmpty()) return "(no usage recorded)";

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Cost: $%.4f", totalCostUsd));
        if (totalDurationMs > 0) {
            sb.append(String.format(" | %.1fs", totalDurationMs / 1000.0));
        }

        usageByModel.forEach((model, counts) -> {
            sb.append(String.format("\n  %-35s in=%-6d out=%-6d",
                    model, counts[0], counts[1]));
            if (counts[2] > 0) sb.append(String.format(" cacheRead=%-6d", counts[2]));
            if (counts[3] > 0) sb.append(String.format(" cacheWrite=%-6d", counts[3]));
        });

        return sb.toString();
    }

    public void reset() {
        usageByModel.clear();
        totalCostUsd = 0.0;
        totalDurationMs = 0;
    }

    // -------------------------------------------------------------------------

    private double calculateCost(String model, Usage usage) {
        Pricing p = PRICING.getOrDefault(model, new Pricing(3.0, 15.0, 0.30, 3.75));
        return (usage.inputTokens()      * p.input()      / 1_000_000.0)
             + (usage.outputTokens()     * p.output()     / 1_000_000.0)
             + (usage.cacheReadTokens()  * p.cacheRead()  / 1_000_000.0)
             + (usage.cacheWriteTokens() * p.cacheWrite() / 1_000_000.0);
    }
}
