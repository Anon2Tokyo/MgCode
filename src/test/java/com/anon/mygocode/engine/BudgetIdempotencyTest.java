package com.anon.mygocode.engine;

import com.anon.mygocode.budget.*;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BudgetIdempotencyTest {

    @Test
    void recordActual_sameKeyIsCountedOnce() {
        BudgetManager manager = new DefaultBudgetManager(
                BudgetPolicy.defaults(),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        BudgetKey key = new BudgetKey("session-1", "task-1", "agent-1");
        TokenUsage usage = new TokenUsage(100, 50, 0, 0);

        manager.recordActual(key, usage, "anthropic", "claude-sonnet-4-6", "idem-1");
        manager.recordActual(key, usage, "anthropic", "claude-sonnet-4-6", "idem-1");

        BudgetSnapshot snapshot = manager.snapshot(key);
        assertThat(snapshot.taskUsedTokens()).isEqualTo(150);
        assertThat(snapshot.sessionUsedTokens()).isEqualTo(150);
        assertThat(snapshot.agentUsedTokens()).isEqualTo(150);
    }

    @Test
    void recordActual_differentKeysAreCountedSeparately() {
        BudgetManager manager = new DefaultBudgetManager(
                BudgetPolicy.defaults(),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        BudgetKey key1 = new BudgetKey("session-1", "task-1", "agent-1");
        BudgetKey key2 = new BudgetKey("session-1", "task-2", "agent-1");
        TokenUsage usage = new TokenUsage(100, 50, 0, 0);

        manager.recordActual(key1, usage, "anthropic", "claude-sonnet-4-6", "idem-1");
        manager.recordActual(key2, usage, "anthropic", "claude-sonnet-4-6", "idem-2");

        BudgetSnapshot snapshot1 = manager.snapshot(key1);
        BudgetSnapshot snapshot2 = manager.snapshot(key2);

        assertThat(snapshot1.taskUsedTokens()).isEqualTo(150);
        assertThat(snapshot2.taskUsedTokens()).isEqualTo(150);
    }

    @Test
    void recordActual_throwsOnBlankIdempotencyKey() {
        BudgetManager manager = new DefaultBudgetManager(
                BudgetPolicy.defaults(),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        BudgetKey key = new BudgetKey("session-1", "task-1", "agent-1");
        TokenUsage usage = new TokenUsage(100, 50, 0, 0);

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> manager.recordActual(key, usage, "openai", "model", "")
        );

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> manager.recordActual(key, usage, "openai", "model", null)
        );
    }

    @Test
    void recordActual_costIsAddedPerCallNotCumulativeTotal() {
        BudgetManager manager = new DefaultBudgetManager(
                BudgetPolicy.defaults(),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        BudgetKey key = new BudgetKey("session-1", "task-1", "agent-1");
        TokenUsage usage = new TokenUsage(100, 50, 0, 0);

        manager.recordActual(key, usage, "anthropic", "claude-sonnet-4-6", "idem-1");
        manager.recordActual(key, usage, "anthropic", "claude-sonnet-4-6", "idem-2");

        BudgetSnapshot snapshot = manager.snapshot(key);
        // Per call cost: 100*(3/1M) + 50*(15/1M) = 0.00105
        assertThat(snapshot.actualCostUsd()).isCloseTo(0.00210, within(0.000001));
    }
}
