package com.anon.mygocode.budget;

public interface BudgetManager {

    BudgetCheckResult preflight(
            BudgetKey key,
            long estimatedInputTokens,
            long estimatedOutputTokens,
            String model
    );

    void recordActual(
            BudgetKey key,
            TokenUsage usage,
            String provider,
            String model,
            String idempotencyKey
    );

    BudgetSnapshot snapshot(BudgetKey key);

    BudgetSnapshot snapshotBySession(String sessionId);

    BudgetMetricsSnapshot metrics();
}
