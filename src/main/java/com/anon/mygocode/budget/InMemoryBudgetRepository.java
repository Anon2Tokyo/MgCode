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
}