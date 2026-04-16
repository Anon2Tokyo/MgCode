package com.anon.mygocode.budget;

/**
 * Scope of budget tracking.
 */
public enum BudgetScope {
    /** Per-task budget (short-lived, resets after task completion). */
    TASK,

    /** Per-session budget (persists across multiple tasks in same session). */
    SESSION,

    /** Per-agent budget (global limit for a specific agent instance). */
    AGENT
}