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
                state.getInputTokensUsed(), state.getOutputTokensUsed(),
                state.getInputCostUsd(), state.getOutputCostUsd(),
                state.getEstimatedCostUsd(), state.getActualCostUsd(),
                state.getLastPricingSource()
        );
    }

    @Override
    public BudgetSnapshot snapshotBySession(String sessionId, BudgetPolicy policy) {
        long taskUsed = 0;
        long sessionUsed = 0;
        long agentUsed = 0;
        double estimated = 0.0;
        double actual = 0.0;
        long inputTokens = 0;
        long outputTokens = 0;
        double inputCost = 0.0;
        double outputCost = 0.0;
        String source = null;

        for (var entry : states.entrySet()) {
            BudgetKey key = entry.getKey();
            if (sessionId == null || sessionId.equals(key.sessionId())) {
                BudgetState s = entry.getValue();
                taskUsed += s.getTaskUsedTokens();
                sessionUsed += s.getSessionUsedTokens();
                agentUsed += s.getAgentUsedTokens();
                inputTokens += s.getInputTokensUsed();
                outputTokens += s.getOutputTokensUsed();
                inputCost += s.getInputCostUsd();
                outputCost += s.getOutputCostUsd();
                estimated += s.getEstimatedCostUsd();
                actual += s.getActualCostUsd();
                source = mergeSource(source, s.getLastPricingSource());
            }
        }

        return new BudgetSnapshot(
                taskUsed, policy.defaultTaskBudgetTokens(),
                sessionUsed, policy.defaultSessionBudgetTokens(),
                agentUsed, policy.defaultAgentBudgetTokens(),
                inputTokens, outputTokens,
                inputCost, outputCost,
                estimated, actual,
                source
        );
    }

    private String mergeSource(String current, String incoming) {
        if (incoming == null || incoming.isBlank()) return current;
        if (current == null || current.isBlank()) return incoming;
        if (current.equals(incoming)) return current;
        return "mixed";
    }
}
