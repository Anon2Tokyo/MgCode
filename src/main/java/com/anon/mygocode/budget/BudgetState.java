package com.anon.mygocode.budget;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.DoubleAdder;

/**
 * Mutable in-memory state for one logical budget key.
 * Thread-safe using AtomicLong for lock-free concurrent updates.
 */
public class BudgetState {

    private final AtomicLong taskUsedTokens = new AtomicLong(0);
    private final AtomicLong sessionUsedTokens = new AtomicLong(0);
    private final AtomicLong agentUsedTokens = new AtomicLong(0);
    private final DoubleAdder estimatedCostUsd = new DoubleAdder();
    private final DoubleAdder actualCostUsd = new DoubleAdder();

    public long getTaskUsedTokens() {
        return taskUsedTokens.get();
    }

    public long getSessionUsedTokens() {
        return sessionUsedTokens.get();
    }

    public long getAgentUsedTokens() {
        return agentUsedTokens.get();
    }

    public double getEstimatedCostUsd() {
        return estimatedCostUsd.sum();
    }

    public double getActualCostUsd() {
        return actualCostUsd.sum();
    }

    public static BudgetState restored(long taskTokens,
                                       long sessionTokens,
                                       long agentTokens,
                                       double estimatedCostUsd,
                                       double actualCostUsd) {
        BudgetState state = new BudgetState();
        if (taskTokens > 0 || sessionTokens > 0 || agentTokens > 0 || estimatedCostUsd > 0 || actualCostUsd > 0) {
            state.taskUsedTokens.addAndGet(Math.max(0, taskTokens));
            state.sessionUsedTokens.addAndGet(Math.max(0, sessionTokens));
            state.agentUsedTokens.addAndGet(Math.max(0, agentTokens));
            state.estimatedCostUsd.add(Math.max(0.0, estimatedCostUsd));
            state.actualCostUsd.add(Math.max(0.0, actualCostUsd));
        }
        return state;
    }

    /**
     * Atomically add token usage and cost to all scopes.
     *
     * @param taskTokens tokens used in task scope
     * @param sessionTokens tokens used in session scope
     * @param agentTokens tokens used in agent scope
     * @param costUsd cost in USD
     */
    public void addActual(long taskTokens, long sessionTokens, long agentTokens, double costUsd) {
        long safeTaskTokens = Math.max(0, taskTokens);
        long safeSessionTokens = Math.max(0, sessionTokens);
        long safeAgentTokens = Math.max(0, agentTokens);
        double safeCostUsd = Math.max(0.0, costUsd);

        taskUsedTokens.addAndGet(safeTaskTokens);
        sessionUsedTokens.addAndGet(safeSessionTokens);
        agentUsedTokens.addAndGet(safeAgentTokens);
        actualCostUsd.add(safeCostUsd);
    }
}
