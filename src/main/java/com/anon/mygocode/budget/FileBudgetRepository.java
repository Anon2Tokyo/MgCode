package com.anon.mygocode.budget;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * File-backed budget repository.
 * Stores all budget key states in a single JSON file for restart recovery.
 */
public class FileBudgetRepository implements BudgetRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());

    private final ConcurrentHashMap<BudgetKey, BudgetState> states = new ConcurrentHashMap<>();
    private final Path stateFile;

    public FileBudgetRepository(Path stateFile) {
        this.stateFile = stateFile;
        loadFromDisk();
    }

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
        long inputTokens = 0;
        long outputTokens = 0;
        double inputCost = 0.0;
        double outputCost = 0.0;
        double estimated = 0.0;
        double actual = 0.0;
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

    @Override
    public synchronized void save(BudgetKey key, BudgetState state) {
        states.put(key, state);
        writeToDisk();
    }

    private void loadFromDisk() {
        if (stateFile == null || !Files.exists(stateFile)) {
            return;
        }
        try {
            List<PersistedBudgetState> persisted = MAPPER.readValue(
                    stateFile.toFile(),
                    new TypeReference<List<PersistedBudgetState>>() {}
            );
            for (PersistedBudgetState p : persisted) {
                BudgetKey key = new BudgetKey(p.sessionId(), p.taskId(), p.agentId());
                BudgetState state = BudgetState.restored(
                        p.taskUsedTokens(),
                        p.sessionUsedTokens(),
                        p.agentUsedTokens(),
                        p.inputTokensUsed(),
                        p.outputTokensUsed(),
                        p.inputCostUsd(),
                        p.outputCostUsd(),
                        p.estimatedCostUsd(),
                        p.actualCostUsd(),
                        p.pricingSource()
                );
                states.put(key, state);
            }
        } catch (IOException ignored) {
            // Best effort load; keep running with empty in-memory state.
        }
    }

    private void writeToDisk() {
        if (stateFile == null) {
            return;
        }
        try {
            Path parent = stateFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            List<PersistedBudgetState> persisted = new ArrayList<>();
            for (var entry : states.entrySet()) {
                BudgetKey key = entry.getKey();
                BudgetState state = entry.getValue();
                persisted.add(new PersistedBudgetState(
                        key.sessionId(),
                        key.taskId(),
                        key.agentId(),
                        state.getTaskUsedTokens(),
                        state.getSessionUsedTokens(),
                        state.getAgentUsedTokens(),
                        state.getInputTokensUsed(),
                        state.getOutputTokensUsed(),
                        state.getInputCostUsd(),
                        state.getOutputCostUsd(),
                        state.getEstimatedCostUsd(),
                        state.getActualCostUsd(),
                        state.getLastPricingSource()
                ));
            }
            MAPPER.writerWithDefaultPrettyPrinter().writeValue(stateFile.toFile(), persisted);
        } catch (IOException ignored) {
            // Best effort persistence; do not crash user flow.
        }
    }

    private record PersistedBudgetState(
            String sessionId,
            String taskId,
            String agentId,
            long taskUsedTokens,
            long sessionUsedTokens,
            long agentUsedTokens,
            long inputTokensUsed,
            long outputTokensUsed,
            double inputCostUsd,
            double outputCostUsd,
            double estimatedCostUsd,
            double actualCostUsd,
            String pricingSource
    ) {}

    private String mergeSource(String current, String incoming) {
        if (incoming == null || incoming.isBlank()) return current;
        if (current == null || current.isBlank()) return incoming;
        if (current.equals(incoming)) return current;
        return "mixed";
    }
}
