package com.anon.mygocode.budget;

/**
 * Budget decision returned by preflight checks.
 */
public enum BudgetDecision {
    /** Request is within budget, proceed normally. */
    ALLOW,

    /** Approaching budget limit, log warning but continue. */
    WARN,

    /** High budget pressure, delay before proceeding. Check delayMs for wait time. */
    DELAY,

    /** Budget exceeded, reject request. User must increase budget or wait for reset. */
    BLOCK
}