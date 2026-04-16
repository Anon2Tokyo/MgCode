package com.anon.mygocode.budget;

import java.util.List;

public record BudgetCheckResult(
        BudgetDecision decision,
        long delayMs,
        List<String> warnings,
        String reason
) {
    public boolean canProceed() {
        return decision != BudgetDecision.BLOCK;
    }
}