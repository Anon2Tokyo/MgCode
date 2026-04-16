package com.anon.mygocode.budget;

/**
 * Circuit breaker key scope strategy.
 * Determines how circuit breakers are isolated across different dimensions.
 */
public enum CircuitBreakerKeyScope {
    /** One circuit breaker per session - all tasks in same session share the breaker. */
    SESSION,

    /** One circuit breaker per task - tasks are isolated from each other. */
    TASK,

    /** One circuit breaker per agent - agents are isolated from each other. */
    AGENT
}
