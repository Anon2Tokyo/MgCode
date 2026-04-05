package com.anon.mygocode.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
}
