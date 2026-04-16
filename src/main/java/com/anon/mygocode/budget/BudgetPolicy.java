package com.anon.mygocode.budget;

/**
 * Runtime budget policy.
 */
public record BudgetPolicy(
        boolean enabled,
        boolean hardLimit,
        double warningThreshold,
        double backpressureThreshold,
        int maxBackpressureDelayMs,
        long defaultTaskBudgetTokens,
        long defaultSessionBudgetTokens,
        long defaultAgentBudgetTokens,
        boolean circuitBreakerEnabled,
        CircuitBreakerKeyScope circuitBreakerKeyScope,
        int circuitBreakerFailureThreshold,
        long circuitBreakerResetTimeoutMs,
        int circuitBreakerHalfOpenRequests
) {
    public static BudgetPolicy defaults() {
        return new BudgetPolicy(
                true,
                false,
                0.8,
                0.8,
                5_000,
                10_000,
                50_000,
                10_000,
                true,
                CircuitBreakerKeyScope.SESSION,
                5,
                300_000,
                3
        );
    }
}
