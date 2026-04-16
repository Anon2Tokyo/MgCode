package com.anon.mygocode.budget;

import java.util.concurrent.ConcurrentHashMap;

public class InMemoryBudgetRepository implements BudgetRepository {

    private final ConcurrentHashMap<BudgetKey, BudgetState> states = new ConcurrentHashMap<>();

    @Override
    public BudgetState getOrCreate(BudgetKey key) {
        return states.computeIfAbsent(key, ignored -> new BudgetState());
    }

    @Override
    public BudgetSnapshot snapshot(BudgetKey key, BudgetPolicy policy) {
        BudgetState state = states.getOrDefault(key, new BudgetState());
        return new BudgetSnapshot(
                state.getTaskUsedTokens(), policy.defaultTaskBudgetTokens(),
                state.getSessionUsedTokens(), policy.defaultSessionBudgetTokens(),
                state.getAgentUsedTokens(), policy.defaultAgentBudgetTokens(),
                state.getEstimatedCostUsd(), state.getActualCostUsd()
        );
    }

    @Override
    public BudgetSnapshot snapshotBySession(String sessionId, BudgetPolicy policy) {
        long taskUsed = 0;
        long sessionUsed = 0;
        long agentUsed = 0;
        double estimated = 0.0;
        double actual = 0.0;

        for (var entry : states.entrySet()) {
            BudgetKey key = entry.getKey();
            if (sessionId == null || sessionId.equals(key.sessionId())) {
                BudgetState s = entry.getValue();
                taskUsed += s.getTaskUsedTokens();
                sessionUsed += s.getSessionUsedTokens();
                agentUsed += s.getAgentUsedTokens();
                estimated += s.getEstimatedCostUsd();
                actual += s.getActualCostUsd();
            }
        }

        return new BudgetSnapshot(
                taskUsed, policy.defaultTaskBudgetTokens(),
                sessionUsed, policy.defaultSessionBudgetTokens(),
                agentUsed, policy.defaultAgentBudgetTokens(),
                estimated, actual
        );
    }
}
