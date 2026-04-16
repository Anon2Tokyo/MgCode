package com.anon.mygocode.engine;

import com.anon.mygocode.budget.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class FileBudgetRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void saveAndReload_persistsBudgetState() {
        Path stateFile = tempDir.resolve("budget-state.json");
        BudgetKey key = new BudgetKey("session-1", "task-1", "agent-1");

        FileBudgetRepository repo1 = new FileBudgetRepository(stateFile);
        BudgetState state = repo1.getOrCreate(key);
        state.addActual(120, 120, 120, 0.01);
        repo1.save(key, state);

        FileBudgetRepository repo2 = new FileBudgetRepository(stateFile);
        BudgetSnapshot snapshot = repo2.snapshot(key, BudgetPolicy.defaults());

        assertThat(snapshot.taskUsedTokens()).isEqualTo(120);
        assertThat(snapshot.sessionUsedTokens()).isEqualTo(120);
        assertThat(snapshot.agentUsedTokens()).isEqualTo(120);
        assertThat(snapshot.actualCostUsd()).isEqualTo(0.01);
    }

    @Test
    void snapshotBySession_aggregatesAllKeysInSession() {
        Path stateFile = tempDir.resolve("budget-state.json");
        FileBudgetRepository repo = new FileBudgetRepository(stateFile);

        BudgetKey k1 = new BudgetKey("session-1", "task-1", "agent-1");
        BudgetKey k2 = new BudgetKey("session-1", "task-2", "agent-1");
        BudgetKey k3 = new BudgetKey("session-2", "task-9", "agent-9");

        BudgetState s1 = repo.getOrCreate(k1);
        s1.addActual(10, 10, 10, 0.001);
        repo.save(k1, s1);

        BudgetState s2 = repo.getOrCreate(k2);
        s2.addActual(20, 20, 20, 0.002);
        repo.save(k2, s2);

        BudgetState s3 = repo.getOrCreate(k3);
        s3.addActual(99, 99, 99, 0.009);
        repo.save(k3, s3);

        BudgetSnapshot snapshot = repo.snapshotBySession("session-1", BudgetPolicy.defaults());
        assertThat(snapshot.sessionUsedTokens()).isEqualTo(30);
        assertThat(snapshot.actualCostUsd()).isEqualTo(0.003);
    }
}

