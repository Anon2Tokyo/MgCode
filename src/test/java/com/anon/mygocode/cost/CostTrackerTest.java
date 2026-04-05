package com.anon.mygocode.cost;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class CostTrackerTest {

    @Test
    void addUsage_accumulatesCost() {
        CostTracker tracker = new CostTracker();
        tracker.addUsage("claude-sonnet-4-6",
                CostTracker.Usage.of(1_000_000, 1_000_000), 1000);
        // sonnet: $3/M input + $15/M output = $18
        assertThat(tracker.getTotalCostUsd()).isCloseTo(18.0, within(0.001));
    }

    @Test
    void addUsage_multipleModels_sumsCosts() {
        CostTracker tracker = new CostTracker();
        tracker.addUsage("claude-sonnet-4-6", CostTracker.Usage.of(1_000_000, 0), 500);
        tracker.addUsage("claude-opus-4-6",   CostTracker.Usage.of(1_000_000, 0), 500);
        // sonnet $3 + opus $15 = $18
        assertThat(tracker.getTotalCostUsd()).isCloseTo(18.0, within(0.001));
    }

    @Test
    void formatSummary_containsModelAndCost() {
        CostTracker tracker = new CostTracker();
        tracker.addUsage("claude-sonnet-4-6", CostTracker.Usage.of(100, 200), 300);
        String summary = tracker.formatSummary();
        assertThat(summary).contains("Cost:").contains("claude-sonnet-4-6");
    }

    @Test
    void reset_clearsCost() {
        CostTracker tracker = new CostTracker();
        tracker.addUsage("claude-sonnet-4-6", CostTracker.Usage.of(1_000_000, 0), 0);
        tracker.reset();
        assertThat(tracker.getTotalCostUsd()).isZero();
        assertThat(tracker.formatSummary()).isEqualTo("(no usage recorded)");
    }
}
