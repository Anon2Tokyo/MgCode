package com.anon.mygocode.budget;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Simple thread-safe circuit breaker for budget preflight protection.
 * Prevents repeated budget exceed attempts by temporarily blocking requests.
 *
 * State transitions:
 * CLOSED → OPEN: When failure count reaches threshold
 * OPEN → HALF_OPEN: After reset timeout expires
 * HALF_OPEN → CLOSED: On success
 * HALF_OPEN → OPEN: On failure
 */
public class CircuitBreaker {

    private static final Logger log = LoggerFactory.getLogger(CircuitBreaker.class);

    private final int failureThreshold;
    private final long resetTimeoutMs;
    private final int halfOpenRequests;

    private CircuitState state = CircuitState.CLOSED;
    private int failureCount = 0;
    private long openedAtEpochMs = 0;
    private int halfOpenTried = 0;

    /**
     * Creates a new circuit breaker.
     *
     * @param failureThreshold number of failures before opening circuit (min 1)
     * @param resetTimeoutMs time in ms before transitioning from OPEN to HALF_OPEN (min 1)
     * @param halfOpenRequests max requests allowed in HALF_OPEN state (min 1)
     */
    public CircuitBreaker(int failureThreshold, long resetTimeoutMs, int halfOpenRequests) {
        this.failureThreshold = Math.max(1, failureThreshold);
        this.resetTimeoutMs = Math.max(1, resetTimeoutMs);
        this.halfOpenRequests = Math.max(1, halfOpenRequests);
    }

    /**
     * Check if request should be allowed based on current circuit state.
     *
     * @param nowEpochMs current timestamp in milliseconds
     * @return true if request is allowed, false if circuit is open
     */
    public synchronized boolean allowRequest(long nowEpochMs) {
        if (state == CircuitState.CLOSED) {
            return true;
        }
        if (state == CircuitState.OPEN) {
            if ((nowEpochMs - openedAtEpochMs) >= resetTimeoutMs) {
                log.info("Circuit breaker transitioning from OPEN to HALF_OPEN for testing");
                state = CircuitState.HALF_OPEN;
                halfOpenTried = 0;
            } else {
                long remainingMs = resetTimeoutMs - (nowEpochMs - openedAtEpochMs);
                log.debug("Circuit breaker is OPEN, {}ms until reset", remainingMs);
                return false;
            }
        }
        if (state == CircuitState.HALF_OPEN) {
            if (halfOpenTried >= halfOpenRequests) {
                log.debug("Circuit breaker HALF_OPEN: max test requests ({}) reached", halfOpenRequests);
                return false;
            }
            halfOpenTried++;
            log.debug("Circuit breaker HALF_OPEN: allowing test request {}/{}", halfOpenTried, halfOpenRequests);
            return true;
        }
        return true;
    }

    /**
     * Record a failure event. May trip the circuit breaker if threshold exceeded.
     *
     * @param nowEpochMs current timestamp in milliseconds
     */
    public synchronized void onFailure(long nowEpochMs) {
        if (state == CircuitState.HALF_OPEN) {
            log.warn("Circuit breaker tripped from HALF_OPEN to OPEN");
            open(nowEpochMs);
            return;
        }
        failureCount++;
        if (failureCount >= failureThreshold) {
            log.warn("Circuit breaker opened after {} failures (threshold: {})", failureCount, failureThreshold);
            open(nowEpochMs);
        } else {
            log.debug("Circuit breaker failure {}/{}", failureCount, failureThreshold);
        }
    }

    /**
     * Record a success event. Resets failure count or closes circuit from half-open.
     */
    public synchronized void onSuccess() {
        if (state == CircuitState.HALF_OPEN) {
            log.info("Circuit breaker closed - service recovered from HALF_OPEN");
            close();
            return;
        }
        if (state == CircuitState.CLOSED) {
            failureCount = 0;
        }
    }

    /**
     * Get current circuit state.
     *
     * @return current state (CLOSED, OPEN, or HALF_OPEN)
     */
    public synchronized CircuitState state() {
        return state;
    }

    private void open(long nowEpochMs) {
        state = CircuitState.OPEN;
        openedAtEpochMs = nowEpochMs;
        failureCount = 0;
        halfOpenTried = 0;
    }

    private void close() {
        state = CircuitState.CLOSED;
        failureCount = 0;
        halfOpenTried = 0;
        openedAtEpochMs = 0;
    }
}