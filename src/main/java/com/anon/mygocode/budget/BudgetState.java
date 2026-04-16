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
    private final AtomicLong inputTokensUsed = new AtomicLong(0);
    private final AtomicLong outputTokensUsed = new AtomicLong(0);
    private final DoubleAdder estimatedCostUsd = new DoubleAdder();
    private final DoubleAdder inputCostUsd = new DoubleAdder();
    private final DoubleAdder outputCostUsd = new DoubleAdder();
    private final DoubleAdder actualCostUsd = new DoubleAdder();
    private volatile String lastPricingSource;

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

    public long getInputTokensUsed() {
        return inputTokensUsed.get();
    }

    public long getOutputTokensUsed() {
        return outputTokensUsed.get();
    }

    public double getInputCostUsd() {
        return inputCostUsd.sum();
    }

    public double getOutputCostUsd() {
        return outputCostUsd.sum();
    }

    public double getActualCostUsd() {
        return actualCostUsd.sum();
    }

    public String getLastPricingSource() {
        return lastPricingSource;
    }

    public static BudgetState restored(long taskTokens,
                                       long sessionTokens,
                                       long agentTokens,
                                       long inputTokens,
                                       long outputTokens,
                                       double inputCostUsd,
                                       double outputCostUsd,
                                       double estimatedCostUsd,
                                       double actualCostUsd,
                                       String pricingSource) {
        BudgetState state = new BudgetState();
        if (taskTokens > 0 || sessionTokens > 0 || agentTokens > 0 || inputTokens > 0 || outputTokens > 0
                || estimatedCostUsd > 0 || inputCostUsd > 0 || outputCostUsd > 0 || actualCostUsd > 0) {
            state.taskUsedTokens.addAndGet(Math.max(0, taskTokens));
            state.sessionUsedTokens.addAndGet(Math.max(0, sessionTokens));
            state.agentUsedTokens.addAndGet(Math.max(0, agentTokens));
            state.inputTokensUsed.addAndGet(Math.max(0, inputTokens));
            state.outputTokensUsed.addAndGet(Math.max(0, outputTokens));
            state.estimatedCostUsd.add(Math.max(0.0, estimatedCostUsd));
            state.inputCostUsd.add(Math.max(0.0, inputCostUsd));
            state.outputCostUsd.add(Math.max(0.0, outputCostUsd));
            state.actualCostUsd.add(Math.max(0.0, actualCostUsd));
            state.lastPricingSource = pricingSource;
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
        addActual(taskTokens, sessionTokens, agentTokens, 0, 0, 0.0, 0.0, costUsd, null);
    }

    public void addActual(long taskTokens,
                          long sessionTokens,
                          long agentTokens,
                          long inputTokens,
                          long outputTokens,
                          double inputCostUsd,
                          double outputCostUsd,
                          double costUsd,
                          String pricingSource) {
        long safeTaskTokens = Math.max(0, taskTokens);
        long safeSessionTokens = Math.max(0, sessionTokens);
        long safeAgentTokens = Math.max(0, agentTokens);
        long safeInputTokens = Math.max(0, inputTokens);
        long safeOutputTokens = Math.max(0, outputTokens);
        double safeInputCostUsd = Math.max(0.0, inputCostUsd);
        double safeOutputCostUsd = Math.max(0.0, outputCostUsd);
        double safeCostUsd = Math.max(0.0, costUsd);

        taskUsedTokens.addAndGet(safeTaskTokens);
        sessionUsedTokens.addAndGet(safeSessionTokens);
        agentUsedTokens.addAndGet(safeAgentTokens);
        inputTokensUsed.addAndGet(safeInputTokens);
        outputTokensUsed.addAndGet(safeOutputTokens);
        this.inputCostUsd.add(safeInputCostUsd);
        this.outputCostUsd.add(safeOutputCostUsd);
        actualCostUsd.add(safeCostUsd);
        if (pricingSource != null && !pricingSource.isBlank()) {
            this.lastPricingSource = pricingSource;
        }
    }
}
