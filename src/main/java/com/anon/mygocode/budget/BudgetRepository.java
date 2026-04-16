package com.anon.mygocode.budget;

public interface BudgetRepository {

    BudgetState getOrCreate(BudgetKey key);

    BudgetSnapshot snapshot(BudgetKey key, BudgetPolicy policy);
}