package com.anon.mygocode.context;

import com.anon.mygocode.config.AppConfig;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SystemPromptBuilderTest {

    private AppConfig config() {
        return AppConfig.builder()
                .model("claude-sonnet-4-6")
                .provider("anthropic")
                .maxTokens(8192)
                .build();
    }

    @Test
    void build_containsRequiredSections() {
        String prompt = new SystemPromptBuilder(config()).build();
        assertThat(prompt)
                .contains("mygo-code")
                .contains("Working directory")
                .contains("Guidelines")
                .contains("Tool Usage");
    }

    @Test
    void build_withMemory_includesMemorySection() {
        String prompt = new SystemPromptBuilder(config())
                .withMemory("## Key facts\n- Java project")
                .build();
        assertThat(prompt).contains("Memory (KAIROS)").contains("Key facts");
    }

    @Test
    void build_withoutMemory_excludesMemorySection() {
        String prompt = new SystemPromptBuilder(config()).build();
        assertThat(prompt).doesNotContain("Memory (KAIROS)");
    }

    @Test
    void build_withSkill_appendsSkillPrompt() {
        String prompt = new SystemPromptBuilder(config())
                .withSkill("## Skill: review\nReview code changes.")
                .build();
        assertThat(prompt).contains("Skill: review");
    }
}
