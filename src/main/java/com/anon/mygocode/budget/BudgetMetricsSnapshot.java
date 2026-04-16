package com.anon.mygocode.budget;

public record BudgetMetricsSnapshot(
        long preflightRequests,
        long budgetExceededTotal,
        long delayDecisionsTotal,
        long blockDecisionsTotal,
        long circuitOpenRejectionsTotal,
        long totalTokensRecorded,
        long inputTokensRecorded,
        long outputTokensRecorded,
        double inputCostUsd,
        double outputCostUsd,
        double totalCostUsd,
        String lastPricingSource,
        long fallbackPricingUses,
        long backpressureDelaySamples,
        long backpressureDelayTotalMs,
        long backpressureDelayMaxMs,
        double exceededRate
) {}
