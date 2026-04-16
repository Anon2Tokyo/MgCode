package com.anon.mygocode.budget;

public interface BudgetRepository {

    BudgetState getOrCreate(BudgetKey key);

    BudgetSnapshot snapshot(BudgetKey key, BudgetPolicy policy);

    BudgetSnapshot snapshotBySession(String sessionId, BudgetPolicy policy);

    default void save(BudgetKey key, BudgetState state) {
        // No-op for in-memory repositories.
    }
}
