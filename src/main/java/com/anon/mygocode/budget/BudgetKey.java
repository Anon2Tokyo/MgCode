package com.anon.mygocode.budget;

import java.util.Objects;

/**
 * Unique identifier for a budget scope.
 * Used as key in ConcurrentHashMap, so all fields must be non-null.
 */
public record BudgetKey(
        String sessionId,
        String taskId,
        String agentId
) {
    public BudgetKey {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        Objects.requireNonNull(taskId, "taskId must not be null");
        Objects.requireNonNull(agentId, "agentId must not be null");
    }
}