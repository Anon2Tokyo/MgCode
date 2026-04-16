package com.anon.mygocode.budget;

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
    private final PricingResolver pricingResolver;
    private final BudgetMetrics metrics = new BudgetMetrics();
    private final ConcurrentHashMap<String, CircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();

    public DefaultBudgetManager(BudgetPolicy policy,
                                BudgetRepository repository,
                                IdempotencyStore idempotencyStore) {
        this(policy, repository, idempotencyStore, PricingResolver.defaultResolver());
    }

    public DefaultBudgetManager(BudgetPolicy policy,
                                BudgetRepository repository,
                                IdempotencyStore idempotencyStore,
                                PricingResolver pricingResolver) {
        this.policy = policy;
        this.repository = repository;
        this.idempotencyStore = idempotencyStore;
        this.pricingResolver = pricingResolver;
    }

    @Override
    public BudgetCheckResult preflight(BudgetKey key, long estimatedInputTokens, long estimatedOutputTokens, String model) {
        if (!policy.enabled()) {
            BudgetCheckResult result = new BudgetCheckResult(BudgetDecision.ALLOW, 0, List.of(), null);
            metrics.onPreflight(result.decision(), result.delayMs(), result.reason());
            return result;
        }
        long now = System.currentTimeMillis();
        CircuitBreaker breaker = circuitBreakerFor(key);
        if (breaker != null && !breaker.allowRequest(now)) {
            BudgetCheckResult result = new BudgetCheckResult(BudgetDecision.BLOCK, 0, List.of(),
                    "circuit breaker open due to repeated budget exceed");
            metrics.onPreflight(result.decision(), result.delayMs(), result.reason());
            maybeLogAlerts();
            return result;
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
            BudgetCheckResult result = new BudgetCheckResult(BudgetDecision.BLOCK, 0, List.of(), "budget exceeded");
            metrics.onPreflight(result.decision(), result.delayMs(), result.reason());
            maybeLogAlerts();
            return result;
        }
        if (!overAnyLimit && breaker != null) {
            breaker.onSuccess();
        }

        double maxRatio = Math.max(
                (double) projectedTask / taskLimit,
                Math.max((double) projectedSession / sessionLimit, (double) projectedAgent / agentLimit));

        if (maxRatio >= policy.backpressureThreshold()) {
            long delayMs = calculateBackpressureDelay(maxRatio, policy.maxBackpressureDelayMs());
            BudgetCheckResult result = new BudgetCheckResult(BudgetDecision.DELAY, delayMs, List.of("high budget pressure"), null);
            metrics.onPreflight(result.decision(), result.delayMs(), result.reason());
            maybeLogAlerts();
            return result;
        }
        if (maxRatio >= policy.warningThreshold()) {
            BudgetCheckResult result = new BudgetCheckResult(BudgetDecision.WARN, 0, List.of("approaching budget limit"), null);
            metrics.onPreflight(result.decision(), result.delayMs(), result.reason());
            maybeLogAlerts();
            return result;
        }
        BudgetCheckResult result = new BudgetCheckResult(BudgetDecision.ALLOW, 0, List.of(), null);
        metrics.onPreflight(result.decision(), result.delayMs(), result.reason());
        maybeLogAlerts();
        return result;
    }

    @Override
    public void recordActual(BudgetKey key, TokenUsage usage, String provider, String model, String idempotencyKey) {
        if (!policy.enabled()) {
            return;
        }
        if (!idempotencyStore.markIfAbsent(idempotencyKey)) {
            return;
        }

        CostCalculation calc = estimateCost(provider, model, usage);
        long total = usage.totalTokens();
        BudgetState state = repository.getOrCreate(key);
        // AtomicLong.addAndGet() is thread-safe, no synchronization needed
        state.addActual(
                total, total, total,
                calc.billableInputTokens(),
                calc.billableOutputTokens(),
                calc.inputCostUsd(),
                calc.outputCostUsd(),
                calc.totalCostUsd(),
                calc.pricingSource()
        );
        repository.save(key, state);
        metrics.onRecord(
                calc.billableInputTokens(),
                calc.billableOutputTokens(),
                total,
                calc.inputCostUsd(),
                calc.outputCostUsd(),
                calc.totalCostUsd(),
                calc.pricingSource()
        );
    }

    @Override
    public BudgetSnapshot snapshot(BudgetKey key) {
        return repository.snapshot(key, policy);
    }

    @Override
    public BudgetSnapshot snapshotBySession(String sessionId) {
        return repository.snapshotBySession(sessionId, policy);
    }

    @Override
    public BudgetMetricsSnapshot metrics() {
        return metrics.snapshot();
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
    private CostCalculation estimateCost(String provider, String model, TokenUsage usage) {
        PriceResolution price = pricingResolver.resolve(provider, model);
        long billableInputTokens = Math.max(0, usage.inputTokens())
                + Math.max(0, usage.cacheReadTokens())
                + Math.max(0, usage.cacheWriteTokens());
        long billableOutputTokens = Math.max(0, usage.outputTokens());

        double inputCostUsd = (billableInputTokens / 1000.0) * price.inputPer1k();
        double outputCostUsd = (billableOutputTokens / 1000.0) * price.outputPer1k();
        double totalCostUsd = inputCostUsd + outputCostUsd;
        return new CostCalculation(
                billableInputTokens,
                billableOutputTokens,
                inputCostUsd,
                outputCostUsd,
                totalCostUsd,
                price.source()
        );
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

    private void maybeLogAlerts() {
        if (metrics.shouldAlertExceededRate()) {
            BudgetMetricsSnapshot s = metrics.snapshot();
            log.warn("Budget alert: exceeded_rate={} exceeded_total={} requests={}",
                    String.format("%.4f", s.exceededRate()),
                    s.budgetExceededTotal(),
                    s.preflightRequests());
        }
    }

    private record CostCalculation(
            long billableInputTokens,
            long billableOutputTokens,
            double inputCostUsd,
            double outputCostUsd,
            double totalCostUsd,
            String pricingSource
    ) {}
}
