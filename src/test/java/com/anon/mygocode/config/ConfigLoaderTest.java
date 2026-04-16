package com.anon.mygocode.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigLoaderTest {

    private final ConfigLoader loader = new ConfigLoader();

    @Test
    void load_withNullCliArgs_returnsDefaults(@TempDir Path tempDir) {
        // Run from an empty temp dir so no .mygocode.yaml is found
        String orig = System.getProperty("user.dir");
        System.setProperty("user.dir", tempDir.toString());
        try {
            AppConfig config = loader.load(null, null, null, null);
            assertThat(config.getProvider()).isEqualTo("anthropic");
            assertThat(config.getModel()).isEqualTo("claude-sonnet-4-6");
            assertThat(config.getMaxTokens()).isEqualTo(8192);
        } finally {
            System.setProperty("user.dir", orig);
        }
    }

    @Test
    void load_withCliModel_resolvesAlias() {
        AppConfig config = loader.load("sonnet", null, null, null);
        assertThat(config.getModel()).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void load_withCliModel_opusAlias() {
        AppConfig config = loader.load("opus", null, null, null);
        assertThat(config.getModel()).isEqualTo("claude-opus-4-6");
    }

    @Test
    void load_withFullModelName_passesThrough() {
        AppConfig config = loader.load("claude-sonnet-4-6", null, null, null);
        assertThat(config.getModel()).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void load_cliApiKey_overridesOthers() {
        AppConfig config = loader.load(null, "sk-test-key", null, null);
        assertThat(config.getApiKey()).isEqualTo("sk-test-key");
    }

    @Test
    void load_cliMaxTokens_appliedCorrectly() {
        AppConfig config = loader.load(null, null, null, 4096);
        assertThat(config.getMaxTokens()).isEqualTo(4096);
    }

    @Test
    void load_readsBudgetConfigFromProjectYaml(@TempDir Path tempDir) throws IOException {
        Path yaml = tempDir.resolve(".mygocode.yaml");
        Files.writeString(yaml, String.join("\n",
                "budget_enabled: true",
                "budget_hard_limit: true",
                "task_budget_tokens: 1234",
                "session_budget_tokens: 5678",
                "agent_budget_tokens: 4321",
                "budget_warning_threshold: 0.75",
                "budget_backpressure_threshold: 0.85",
                "budget_max_backpressure_delay_ms: 2222",
                "budget_circuit_breaker_enabled: true",
                "budget_circuit_breaker_key_scope: TASK",
                "budget_circuit_breaker_failure_threshold: 9",
                "budget_circuit_breaker_reset_timeout_ms: 9999",
                "budget_circuit_breaker_half_open_requests: 4",
                "pricing:",
                "  defaults:",
                "    combined_per_1k: 0.005",
                "    input_per_1k: 0.004",
                "    output_per_1k: 0.016",
                "  models:",
                "    openai:",
                "      gpt-4o-mini:",
                "        input_per_1k: 0.00015",
                "        output_per_1k: 0.0006",
                "    deepseek:",
                "      deepseek-chat:",
                "        input_per_1k: 0.00027",
                "        output_per_1k: 0.0011",
                ""
        ));

        String origDir = System.getProperty("user.dir");
        String origHome = System.getProperty("user.home");
        System.setProperty("user.dir", tempDir.toString());
        System.setProperty("user.home", tempDir.toString());
        try {
            AppConfig config = loader.load(null, null, null, null);
            assertThat(config.isBudgetEnabled()).isTrue();
            assertThat(config.isBudgetHardLimit()).isTrue();
            assertThat(config.getTaskBudgetTokens()).isEqualTo(1234);
            assertThat(config.getSessionBudgetTokens()).isEqualTo(5678);
            assertThat(config.getAgentBudgetTokens()).isEqualTo(4321);
            assertThat(config.getBudgetWarningThreshold()).isEqualTo(0.75);
            assertThat(config.getBudgetBackpressureThreshold()).isEqualTo(0.85);
            assertThat(config.getBudgetMaxBackpressureDelayMs()).isEqualTo(2222);
            assertThat(config.isBudgetCircuitBreakerEnabled()).isTrue();
            assertThat(config.getBudgetCircuitBreakerKeyScope()).isEqualTo("TASK");
            assertThat(config.getBudgetCircuitBreakerFailureThreshold()).isEqualTo(9);
            assertThat(config.getBudgetCircuitBreakerResetTimeoutMs()).isEqualTo(9999);
            assertThat(config.getBudgetCircuitBreakerHalfOpenRequests()).isEqualTo(4);
            assertThat(config.getPricingDefaultCombinedPer1k()).isEqualTo(0.005);
            assertThat(config.getPricingDefaultInputPer1k()).isEqualTo(0.004);
            assertThat(config.getPricingDefaultOutputPer1k()).isEqualTo(0.016);
            assertThat(config.getPricingModels()).containsKey("deepseek");
            assertThat(config.getPricingModels().get("deepseek")).containsKey("deepseek-chat");
            PricingEntry deepseek = config.getPricingModels().get("deepseek").get("deepseek-chat");
            assertThat(deepseek.inputPer1k()).isEqualTo(0.00027);
            assertThat(deepseek.outputPer1k()).isEqualTo(0.0011);
        } finally {
            System.setProperty("user.dir", origDir);
            System.setProperty("user.home", origHome);
        }
    }
}
