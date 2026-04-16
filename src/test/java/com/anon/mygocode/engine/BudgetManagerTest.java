package com.anon.mygocode.engine;

import com.anon.mygocode.budget.*;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BudgetManagerTest {

    @Test
    void preflight_returnsAllowBelowWarningThreshold() {
        BudgetManager manager = managerWithPolicy(
                policy(true, false, 0.8, 0.8, 5_000, 10_000, 50_000, 10_000)
        );
        BudgetCheckResult result = manager.preflight(key(), 100, 100, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
        assertThat(result.delayMs()).isZero();
    }

    @Test
    void preflight_returnsWarnAtWarningThreshold() {
        BudgetManager manager = managerWithPolicy(
                policy(true, false, 0.8, 0.95, 5_000, 1_000, 50_000, 50_000)
        );

        // 800 / 1000 = 0.8 => WARN
        BudgetCheckResult result = manager.preflight(key(), 400, 400, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.WARN);
        assertThat(result.warnings()).isNotEmpty();
    }

    @Test
    void preflight_returnsDelayAtBackpressureThreshold() {
        BudgetManager manager = managerWithPolicy(
                policy(true, false, 0.5, 0.8, 5_000, 1_000, 50_000, 50_000)
        );

        // 900 / 1000 = 0.9 => DELAY (750ms bucket)
        BudgetCheckResult result = manager.preflight(key(), 450, 450, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.DELAY);
        assertThat(result.delayMs()).isEqualTo(750);
    }

    @Test
    void preflight_returnsBlockWhenHardLimitExceeded() {
        BudgetManager manager = managerWithPolicy(
                policy(true, true, 0.8, 0.8, 5_000, 1_000, 50_000, 50_000)
        );

        BudgetCheckResult result = manager.preflight(key(), 700, 400, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.BLOCK);
        assertThat(result.canProceed()).isFalse();
    }

    @Test
    void preflight_returnsAllowWhenBudgetDisabled() {
        BudgetManager manager = managerWithPolicy(
                policy(false, true, 0.8, 0.8, 5_000, 100, 100, 100)
        );

        // Even if exceeds limits, should ALLOW when disabled
        BudgetCheckResult result = manager.preflight(key(), 200, 200, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
    }

    @Test
    void preflight_handlesZeroEstimation() {
        BudgetManager manager = managerWithPolicy(
                policy(true, false, 0.8, 0.8, 5_000, 10_000, 50_000, 10_000)
        );

        BudgetCheckResult result = manager.preflight(key(), 0, 0, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
        assertThat(result.delayMs()).isZero();
    }

    @Test
    void preflight_handlesNegativeEstimation() {
        BudgetManager manager = managerWithPolicy(
                policy(true, false, 0.8, 0.8, 5_000, 10_000, 50_000, 10_000)
        );

        // Negative values should be clamped to 0
        BudgetCheckResult result = manager.preflight(key(), -100, -50, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
    }

    @Test
    void preflight_tripsCircuitBreakerAfterConsecutiveFailures() {
        BudgetPolicy p = policyWithCircuitBreaker(2, 10_000);
        BudgetManager manager = managerWithPolicy(p);

        BudgetCheckResult first = manager.preflight(key(), 80, 40, "claude-sonnet-4-6");
        assertThat(first.decision()).isEqualTo(BudgetDecision.BLOCK);

        BudgetCheckResult second = manager.preflight(key(), 80, 40, "claude-sonnet-4-6");
        assertThat(second.decision()).isEqualTo(BudgetDecision.BLOCK);

        // Circuit breaker should now be open
        BudgetCheckResult third = manager.preflight(key(), 1, 1, "claude-sonnet-4-6");
        assertThat(third.decision()).isEqualTo(BudgetDecision.BLOCK);
        assertThat(third.reason()).contains("circuit breaker open");
    }

    @Test
    void preflight_circuitDisabled_doesNotOpenBreaker() {
        BudgetPolicy p = policyWithoutCircuitBreaker();
        BudgetManager manager = managerWithPolicy(p);

        manager.preflight(key(), 80, 40, "claude-sonnet-4-6");
        manager.preflight(key(), 80, 40, "claude-sonnet-4-6");

        BudgetCheckResult result = manager.preflight(key(), 1, 1, "claude-sonnet-4-6");
        assertThat(result.reason() == null || !result.reason().contains("circuit breaker open")).isTrue();
    }

    private BudgetManager managerWithPolicy(BudgetPolicy policy) {
        return new DefaultBudgetManager(
                policy,
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
    }

    private BudgetPolicy policy(boolean enabled,
                                boolean hardLimit,
                                double warningThreshold,
                                double backpressureThreshold,
                                int maxBackpressureDelayMs,
                                long taskBudget,
                                long sessionBudget,
                                long agentBudget) {
        return new BudgetPolicy(
                enabled,
                hardLimit,
                warningThreshold,
                backpressureThreshold,
                maxBackpressureDelayMs,
                taskBudget,
                sessionBudget,
                agentBudget,
                true,
                CircuitBreakerKeyScope.SESSION,
                5,
                300_000,
                3
        );
    }

    private BudgetPolicy policyWithCircuitBreaker(int failureThreshold, long resetTimeoutMs) {
        return new BudgetPolicy(
                true,   // enabled
                true,   // hardLimit
                0.8,    // warningThreshold
                0.8,    // backpressureThreshold
                5_000,  // maxBackpressureDelayMs
                100,    // taskBudget
                100,    // sessionBudget
                100,    // agentBudget
                true,   // circuitBreakerEnabled
                CircuitBreakerKeyScope.SESSION,
                failureThreshold,
                resetTimeoutMs,
                1       // halfOpenRequests
        );
    }

    private BudgetPolicy policyWithoutCircuitBreaker() {
        return new BudgetPolicy(
                true,   // enabled
                true,   // hardLimit
                0.8,    // warningThreshold
                0.8,    // backpressureThreshold
                5_000,  // maxBackpressureDelayMs
                100,    // taskBudget
                100,    // sessionBudget
                100,    // agentBudget
                false,  // circuitBreakerEnabled
                CircuitBreakerKeyScope.SESSION,
                2,
                10_000,
                1
        );
    }

    @Test
    void preflight_circuitBreakerKeyScope_taskIsolation() {
        BudgetPolicy p = new BudgetPolicy(
                true, true, 0.8, 0.8, 5_000,
                100, 100, 100,
                true, CircuitBreakerKeyScope.TASK, 2, 10_000, 1
        );
        BudgetManager manager = managerWithPolicy(p);

        // Task-1 exceeds budget twice
        BudgetKey key1 = new BudgetKey("session-1", "task-1", "agent-1");
        manager.preflight(key1, 80, 40, "model");
        manager.preflight(key1, 80, 40, "model");

        // Task-2 should NOT be affected (different circuit breaker)
        BudgetKey key2 = new BudgetKey("session-1", "task-2", "agent-1");
        BudgetCheckResult result = manager.preflight(key2, 1, 1, "model");
        assertThat(result.reason() == null || !result.reason().contains("circuit breaker open")).isTrue();
    }

    @Test
    void preflight_circuitBreakerKeyScope_sessionSharing() {
        BudgetPolicy p = new BudgetPolicy(
                true, true, 0.8, 0.8, 5_000,
                100, 100, 100,
                true, CircuitBreakerKeyScope.SESSION, 2, 10_000, 1
        );
        BudgetManager manager = managerWithPolicy(p);

        // Task-1 exceeds budget twice in same session
        BudgetKey key1 = new BudgetKey("session-1", "task-1", "agent-1");
        manager.preflight(key1, 80, 40, "model");
        manager.preflight(key1, 80, 40, "model");

        // Task-2 in same session SHOULD be affected (shared circuit breaker)
        BudgetKey key2 = new BudgetKey("session-1", "task-2", "agent-1");
        BudgetCheckResult result = manager.preflight(key2, 1, 1, "model");
        assertThat(result.decision()).isEqualTo(BudgetDecision.BLOCK);
        assertThat(result.reason()).contains("circuit breaker open");
    }

    private BudgetKey key() {
        return new BudgetKey("session-1", "task-1", "agent-1");
    }
}
