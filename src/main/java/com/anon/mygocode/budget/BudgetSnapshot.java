package com.anon.mygocode.budget;

public record BudgetSnapshot(
        long taskUsedTokens,
        long taskLimitTokens,
        long sessionUsedTokens,
        long sessionLimitTokens,
        long agentUsedTokens,
        long agentLimitTokens,
        double estimatedCostUsd,
        double actualCostUsd
) {}