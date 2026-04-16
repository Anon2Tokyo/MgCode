package com.anon.mygocode.budget;

/**
 * Circuit breaker state machine states.
 */
public enum CircuitState {
    /** Normal operation - requests are allowed. */
    CLOSED,

    /** Failure threshold exceeded - requests are blocked until reset timeout. */
    OPEN,

    /** Testing recovery - limited requests allowed to check if service recovered. */
    HALF_OPEN
}