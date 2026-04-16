package com.anon.mygocode.engine;

import com.anon.mygocode.budget.*;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency tests for BudgetManager to verify thread safety.
 */
class BudgetConcurrencyTest {

    @Test
    void recordActual_concurrentUpdatesAreThreadSafe() throws InterruptedException {
        BudgetManager manager = new DefaultBudgetManager(
                BudgetPolicy.defaults(),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        BudgetKey key = new BudgetKey("session-1", "task-1", "agent-1");
        
        int threadCount = 10;
        int updatesPerThread = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(threadCount);

        // All threads will concurrently add 10 tokens each
        for (int i = 0; i < threadCount; i++) {
            final String idempotencyKey = "idem-" + i;
            executor.submit(() -> {
                try {
                    startLatch.await(); // Wait for all threads to be ready
                    
                    for (int j = 0; j < updatesPerThread; j++) {
                        TokenUsage usage = new TokenUsage(10, 0, 0, 0);
                        manager.recordActual(key, usage, "anthropic", "claude-sonnet-4-6",
                                idempotencyKey + "-" + j);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    endLatch.countDown();
                }
            });
        }

        startLatch.countDown(); // Start all threads simultaneously
        boolean completed = endLatch.await(10, TimeUnit.SECONDS);
        assertThat(completed).isTrue();

        BudgetSnapshot snapshot = manager.snapshot(key);
        long expectedTokens = (long) threadCount * updatesPerThread * 10;
        
        // Verify no lost updates
        assertThat(snapshot.taskUsedTokens()).isEqualTo(expectedTokens);
        assertThat(snapshot.sessionUsedTokens()).isEqualTo(expectedTokens);
        assertThat(snapshot.agentUsedTokens()).isEqualTo(expectedTokens);

        executor.shutdown();
    }

    @Test
    void preflight_and_recordActual_concurrentAccessIsSafe() throws InterruptedException {
        BudgetManager manager = new DefaultBudgetManager(
                new BudgetPolicy(true, true, 0.8, 0.8, 5_000, 1000, 1000, 1000, true, CircuitBreakerKeyScope.SESSION, 5, 300_000, 3),
                new InMemoryBudgetRepository(),
                new InMemoryIdempotencyStore()
        );
        BudgetKey key = new BudgetKey("session-1", "task-1", "agent-1");
        
        int threadCount = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(threadCount);

        // Half threads do preflight, half do recordActual
        for (int i = 0; i < threadCount; i++) {
            final int threadIndex = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    
                    if (threadIndex % 2 == 0) {
                        // Even threads: preflight checks
                        for (int j = 0; j < 50; j++) {
                            manager.preflight(key, 10, 5, "model");
                        }
                    } else {
                        // Odd threads: record actual usage
                        for (int j = 0; j < 50; j++) {
                            TokenUsage usage = new TokenUsage(5, 3, 0, 0);
                            manager.recordActual(key, usage, "openai", "model",
                                    "idem-" + threadIndex + "-" + j);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    endLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = endLatch.await(10, TimeUnit.SECONDS);
        assertThat(completed).isTrue();

        // Should complete without exceptions or data corruption
        BudgetSnapshot snapshot = manager.snapshot(key);
        assertThat(snapshot.taskUsedTokens()).isGreaterThanOrEqualTo(0);

        executor.shutdown();
    }

    @Test
    void budgetState_atomicOperationsPreventLostUpdates() throws InterruptedException {
        BudgetState state = new BudgetState();
        int threadCount = 20;
        int incrementsPerThread = 1000;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    for (int j = 0; j < incrementsPerThread; j++) {
                        state.addActual(1, 1, 1, 0.001);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        boolean completed = latch.await(10, TimeUnit.SECONDS);
        assertThat(completed).isTrue();

        long expected = (long) threadCount * incrementsPerThread;
        assertThat(state.getTaskUsedTokens()).isEqualTo(expected);
        assertThat(state.getSessionUsedTokens()).isEqualTo(expected);
        assertThat(state.getAgentUsedTokens()).isEqualTo(expected);

        executor.shutdown();
    }
}
