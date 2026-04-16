package com.anon.mygocode.engine;

import com.anon.mygocode.budget.*;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BudgetManagerTest {

    @Test
    void preflight_returnsAllowBelowWarningThreshold() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(true, false, 0.8, 0.8, 5_000, 10_000, 50_000, 10_000)
        );
        BudgetCheckResult result = manager.preflight(key(), 100, 100, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
        assertThat(result.delayMs()).isZero();
    }

    @Test
    void preflight_returnsWarnAtWarningThreshold() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(true, false, 0.8, 0.95, 5_000, 1_000, 50_000, 50_000)
        );

        // 800 / 1000 = 0.8 => WARN
        BudgetCheckResult result = manager.preflight(key(), 400, 400, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.WARN);
        assertThat(result.warnings()).isNotEmpty();
    }

    @Test
    void preflight_returnsDelayAtBackpressureThreshold() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(true, false, 0.5, 0.8, 5_000, 1_000, 50_000, 50_000)
        );

        // 900 / 1000 = 0.9 => DELAY (750ms bucket)
        BudgetCheckResult result = manager.preflight(key(), 450, 450, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.DELAY);
        assertThat(result.delayMs()).isEqualTo(750);
    }

    @Test
    void preflight_returnsBlockWhenHardLimitExceeded() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(true, true, 0.8, 0.8, 5_000, 1_000, 50_000, 50_000)
        );

        BudgetCheckResult result = manager.preflight(key(), 700, 400, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.BLOCK);
        assertThat(result.canProceed()).isFalse();
    }

    @Test
    void preflight_returnsAllowWhenBudgetDisabled() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(false, true, 0.8, 0.8, 5_000, 100, 100, 100)
        );

        // Even if exceeds limits, should ALLOW when disabled
        BudgetCheckResult result = manager.preflight(key(), 200, 200, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
    }

    @Test
    void preflight_handlesZeroEstimation() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(true, false, 0.8, 0.8, 5_000, 10_000, 50_000, 10_000)
        );

        BudgetCheckResult result = manager.preflight(key(), 0, 0, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
        assertThat(result.delayMs()).isZero();
    }

    @Test
    void preflight_handlesNegativeEstimation() {
        BudgetManager manager = managerWithPolicy(
                new BudgetPolicy(true, false, 0.8, 0.8, 5_000, 10_000, 50_000, 10_000)
        );

        // Negative values should be clamped to 0
        BudgetCheckResult result = manager.preflight(key(), -100, -50, "claude-sonnet-4-6");

        assertThat(result.decision()).isEqualTo(BudgetDecision.ALLOW);
    }

    private BudgetManager managerWithPolicy(BudgetPolicy policy) {
        return new DefaultBudgetManager(
                policy,
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
    }

    private BudgetKey key() {
        return new BudgetKey("session-1", "task-1", "agent-1");
    }
}