package com.anon.mygocode.budget;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight in-process metrics collector for budget subsystem.
 * No Prometheus dependency; values can be printed in CLI or logs.
 */
public class BudgetMetrics {

    private final AtomicLong preflightRequests = new AtomicLong();
    private final AtomicLong budgetExceededTotal = new AtomicLong();
    private final AtomicLong delayDecisionsTotal = new AtomicLong();
    private final AtomicLong blockDecisionsTotal = new AtomicLong();
    private final AtomicLong circuitOpenRejectionsTotal = new AtomicLong();
    private final AtomicLong totalTokensRecorded = new AtomicLong();
    private final AtomicLong inputTokensRecorded = new AtomicLong();
    private final AtomicLong outputTokensRecorded = new AtomicLong();
    private final AtomicLong inputCostMicrosUsd = new AtomicLong();
    private final AtomicLong outputCostMicrosUsd = new AtomicLong();
    private final AtomicLong totalCostMicrosUsd = new AtomicLong();
    private final AtomicLong fallbackPricingUses = new AtomicLong();

    private final AtomicLong backpressureDelaySamples = new AtomicLong();
    private final AtomicLong backpressureDelayTotalMs = new AtomicLong();
    private final AtomicLong backpressureDelayMaxMs = new AtomicLong();

    private final AtomicLong lastAlertBucket = new AtomicLong(-1);
    private volatile String lastPricingSource;

    public void onPreflight(BudgetDecision decision, long delayMs, String reason) {
        preflightRequests.incrementAndGet();
        if (decision == BudgetDecision.DELAY) {
            delayDecisionsTotal.incrementAndGet();
            recordBackpressureDelay(delayMs);
        }
        if (decision == BudgetDecision.BLOCK) {
            blockDecisionsTotal.incrementAndGet();
            budgetExceededTotal.incrementAndGet();
            if (reason != null && reason.contains("circuit breaker open")) {
                circuitOpenRejectionsTotal.incrementAndGet();
            }
        }
    }

    public void onBudgetExceeded() {
        budgetExceededTotal.incrementAndGet();
    }

    public void onRecord(long inputTokens,
                         long outputTokens,
                         long totalTokens,
                         double inputCostUsd,
                         double outputCostUsd,
                         double totalCostUsd,
                         String pricingSource) {
        inputTokensRecorded.addAndGet(Math.max(0, inputTokens));
        outputTokensRecorded.addAndGet(Math.max(0, outputTokens));
        totalTokensRecorded.addAndGet(Math.max(0, totalTokens));
        inputCostMicrosUsd.addAndGet(Math.round(Math.max(0.0, inputCostUsd) * 1_000_000d));
        outputCostMicrosUsd.addAndGet(Math.round(Math.max(0.0, outputCostUsd) * 1_000_000d));
        totalCostMicrosUsd.addAndGet(Math.round(Math.max(0.0, totalCostUsd) * 1_000_000d));
        if (pricingSource != null && !pricingSource.isBlank()) {
            lastPricingSource = pricingSource;
            if (pricingSource.startsWith("fallback")) {
                fallbackPricingUses.incrementAndGet();
            }
        }
    }

    public BudgetMetricsSnapshot snapshot() {
        long requests = preflightRequests.get();
        long exceeded = budgetExceededTotal.get();
        double exceededRate = requests == 0 ? 0.0 : ((double) exceeded / (double) requests);
        double inputCostUsd = inputCostMicrosUsd.get() / 1_000_000d;
        double outputCostUsd = outputCostMicrosUsd.get() / 1_000_000d;
        double totalCostUsd = totalCostMicrosUsd.get() / 1_000_000d;
        return new BudgetMetricsSnapshot(
                requests,
                exceeded,
                delayDecisionsTotal.get(),
                blockDecisionsTotal.get(),
                circuitOpenRejectionsTotal.get(),
                totalTokensRecorded.get(),
                inputTokensRecorded.get(),
                outputTokensRecorded.get(),
                inputCostUsd,
                outputCostUsd,
                totalCostUsd,
                lastPricingSource,
                fallbackPricingUses.get(),
                backpressureDelaySamples.get(),
                backpressureDelayTotalMs.get(),
                backpressureDelayMaxMs.get(),
                exceededRate
        );
    }

    /**
     * @return true when alert condition should be logged now.
     */
    public boolean shouldAlertExceededRate() {
        BudgetMetricsSnapshot s = snapshot();
        if (s.preflightRequests() < 20 || s.exceededRate() <= 0.10) {
            return false;
        }
        long bucket = s.preflightRequests() / 20;
        long previous = lastAlertBucket.get();
        return bucket > previous && lastAlertBucket.compareAndSet(previous, bucket);
    }

    private void recordBackpressureDelay(long delayMs) {
        long safe = Math.max(0, delayMs);
        backpressureDelaySamples.incrementAndGet();
        backpressureDelayTotalMs.addAndGet(safe);
        backpressureDelayMaxMs.getAndUpdate(old -> Math.max(old, safe));
    }
}
