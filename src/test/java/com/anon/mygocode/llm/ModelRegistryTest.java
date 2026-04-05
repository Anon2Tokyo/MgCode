package com.anon.mygocode.llm;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ModelRegistryTest {

    @Test
    void resolve_sonnetAlias_returnsFullName() {
        assertThat(ModelRegistry.resolve("sonnet")).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void resolve_opusAlias_returnsFullName() {
        assertThat(ModelRegistry.resolve("opus")).isEqualTo("claude-opus-4-6");
    }

    @Test
    void resolve_haikuAlias_returnsFullName() {
        assertThat(ModelRegistry.resolve("haiku")).isEqualTo("claude-haiku-4-5-20251001");
    }

    @Test
    void resolve_fullName_passesThrough() {
        assertThat(ModelRegistry.resolve("claude-sonnet-4-6")).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void resolve_null_returnsDefault() {
        assertThat(ModelRegistry.resolve(null)).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void resolve_blank_returnsDefault() {
        assertThat(ModelRegistry.resolve("  ")).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void isKnownAlias_knownAlias_returnsTrue() {
        assertThat(ModelRegistry.isKnownAlias("sonnet")).isTrue();
    }

    @Test
    void isKnownAlias_unknownName_returnsFalse() {
        assertThat(ModelRegistry.isKnownAlias("gpt-4")).isFalse();
    }
}
