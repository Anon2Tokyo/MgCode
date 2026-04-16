package com.anon.mygocode.budget;

import com.anon.mygocode.cost.CostTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Default in-memory budget manager:
 * preflight checks + backpressure + idempotent actual usage recording.
 */
public class DefaultBudgetManager implements BudgetManager {

    private static final Logger log = LoggerFactory.getLogger(DefaultBudgetManager.class);

    private final BudgetPolicy policy;
    private final BudgetRepository repository;
    private final IdempotencyStore idempotencyStore;
    private final ConcurrentHashMap<String, CircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();

    public DefaultBudgetManager(BudgetPolicy policy,
                                BudgetRepository repository,
                                IdempotencyStore idempotencyStore) {
        this.policy = policy;
        this.repository = repository;
        this.idempotencyStore = idempotencyStore;
    }

    @Override
    public BudgetCheckResult preflight(BudgetKey key, long estimatedInputTokens, long estimatedOutputTokens, String model) {
        if (!policy.enabled()) {
            return new BudgetCheckResult(BudgetDecision.ALLOW, 0, List.of(), null);
        }
        long now = System.currentTimeMillis();
        CircuitBreaker breaker = circuitBreakerFor(key);
        if (breaker != null && !breaker.allowRequest(now)) {
            return new BudgetCheckResult(BudgetDecision.BLOCK, 0, List.of(),
                    "circuit breaker open due to repeated budget exceed");
        }

        long estimatedTotal = Math.max(0, estimatedInputTokens) + Math.max(0, estimatedOutputTokens);
        long taskLimit = Math.max(1, policy.defaultTaskBudgetTokens());
        long sessionLimit = Math.max(1, policy.defaultSessionBudgetTokens());
        long agentLimit = Math.max(1, policy.defaultAgentBudgetTokens());

        BudgetState state = repository.getOrCreate(key);
        // AtomicLong.get() is thread-safe, no synchronization needed
        long projectedTask = state.getTaskUsedTokens() + estimatedTotal;
        long projectedSession = state.getSessionUsedTokens() + estimatedTotal;
        long projectedAgent = state.getAgentUsedTokens() + estimatedTotal;

        boolean overAnyLimit = projectedTask > taskLimit
                || projectedSession > sessionLimit
                || projectedAgent > agentLimit;
        if (overAnyLimit && breaker != null) {
            breaker.onFailure(now);
        }
        if (overAnyLimit && policy.hardLimit()) {
            return new BudgetCheckResult(BudgetDecision.BLOCK, 0, List.of(), "budget exceeded");
        }
        if (!overAnyLimit && breaker != null) {
            breaker.onSuccess();
        }

        double maxRatio = Math.max(
                (double) projectedTask / taskLimit,
                Math.max((double) projectedSession / sessionLimit, (double) projectedAgent / agentLimit));

        if (maxRatio >= policy.backpressureThreshold()) {
            long delayMs = calculateBackpressureDelay(maxRatio, policy.maxBackpressureDelayMs());
            return new BudgetCheckResult(BudgetDecision.DELAY, delayMs, List.of("high budget pressure"), null);
        }
        if (maxRatio >= policy.warningThreshold()) {
            return new BudgetCheckResult(BudgetDecision.WARN, 0, List.of("approaching budget limit"), null);
        }
        return new BudgetCheckResult(BudgetDecision.ALLOW, 0, List.of(), null);
    }

    @Override
    public void recordActual(BudgetKey key, TokenUsage usage, String model, String idempotencyKey) {
        if (!policy.enabled()) {
            return;
        }
        if (!idempotencyStore.markIfAbsent(idempotencyKey)) {
            return;
        }

        long total = usage.totalTokens();
        double deltaCost = estimateCost(model, usage);
        BudgetState state = repository.getOrCreate(key);
        // AtomicLong.addAndGet() is thread-safe, no synchronization needed
        state.addActual(total, total, total, deltaCost);
    }

    @Override
    public BudgetSnapshot snapshot(BudgetKey key) {
        return repository.snapshot(key, policy);
    }

    /**
     * Calculate backpressure delay based on budget usage ratio.
     * Uses exponential backoff: higher ratio = longer delay.
     *
     * @param ratio current usage ratio (0.0 - 1.0+)
     * @param maxDelayMs maximum delay in milliseconds
     * @return delay in milliseconds, 0 if below threshold
     */
    private long calculateBackpressureDelay(double ratio, int maxDelayMs) {
        if (ratio >= 1.0) {
            return Math.max(0, maxDelayMs);
        }
        if (ratio >= 0.95) {
            return 1500;
        }
        if (ratio >= 0.90) {
            return 750;
        }
        if (ratio >= 0.85) {
            return 300;
        }
        if (ratio >= 0.80) {
            return 50;
        }
        return 0;
    }

    // Reuse existing pricing table for MVP.
    private double estimateCost(String model, TokenUsage usage) {
        CostTracker.Usage costUsage = new CostTracker.Usage(
                usage.inputTokens(),
                usage.outputTokens(),
                usage.cacheReadTokens(),
                usage.cacheWriteTokens()
        );
        CostTracker tracker = new CostTracker();
        tracker.addUsage(model, costUsage, 0);
        return tracker.getTotalCostUsd();
    }

    private CircuitBreaker circuitBreakerFor(BudgetKey key) {
        if (!policy.circuitBreakerEnabled()) {
            return null;
        }
        String breakerKey = buildCircuitBreakerKey(key);
        return circuitBreakers.computeIfAbsent(
                breakerKey,
                ignored -> new CircuitBreaker(
                        policy.circuitBreakerFailureThreshold(),
                        policy.circuitBreakerResetTimeoutMs(),
                        policy.circuitBreakerHalfOpenRequests()
                )
        );
    }

    private String buildCircuitBreakerKey(BudgetKey key) {
        return switch (policy.circuitBreakerKeyScope()) {
            case SESSION -> "session:" + key.sessionId();
            case TASK -> "task:" + key.taskId();
            case AGENT -> "agent:" + key.agentId();
        };
    }
}
