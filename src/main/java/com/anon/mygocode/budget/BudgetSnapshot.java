package com.anon.mygocode.budget;

public record BudgetSnapshot(
        long taskUsedTokens,
        long taskLimitTokens,
        long sessionUsedTokens,
        long sessionLimitTokens,
        long agentUsedTokens,
        long agentLimitTokens,
        long inputTokensUsed,
        long outputTokensUsed,
        double inputCostUsd,
        double outputCostUsd,
        double estimatedCostUsd,
        double actualCostUsd,
        String pricingSource
) {}
