package com.anon.mygocode.budget;

public record BudgetMetricsSnapshot(
        long preflightRequests,
        long budgetExceededTotal,
        long delayDecisionsTotal,
        long blockDecisionsTotal,
        long circuitOpenRejectionsTotal,
        long totalTokensRecorded,
        double totalCostUsd,
        long backpressureDelaySamples,
        long backpressureDelayTotalMs,
        long backpressureDelayMaxMs,
        double exceededRate
) {}

