package com.anon.mygocode.skills;

import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.config.AppConfig;
import com.anon.mygocode.tools.ToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.*;

class SkillRegistryTest {

    @TempDir Path tempDir;

    private Skill makeSkill(String name, String description) {
        return new Skill(name, description, "", java.util.List.of(), "inline", "project", Path.of("/fake"));
    }

    // -------------------------------------------------------------------------
    // SkillRegistry
    // -------------------------------------------------------------------------

    @Test
    void register_and_find() {
        SkillRegistry registry = new SkillRegistry(new SkillLoader());
        registry.register(makeSkill("commit", "generate commit message"));

        assertThat(registry.find("commit")).isPresent();
        assertThat(registry.find("unknown")).isEmpty();
    }

    @Test
    void buildIndex_formatsNamesAndDescriptions() {
        SkillRegistry registry = new SkillRegistry(new SkillLoader());
        registry.register(makeSkill("commit", "generate commit message"));
        registry.register(makeSkill("review", "review code changes"));

        String index = registry.buildIndex();
        assertThat(index).contains("commit").contains("generate commit message");
        assertThat(index).contains("review").contains("review code changes");
    }

    @Test
    void buildIndex_empty_returnsPlaceholder() {
        SkillRegistry registry = new SkillRegistry(new SkillLoader());
        assertThat(registry.buildIndex()).contains("no skills");
    }

    // -------------------------------------------------------------------------
    // LoadSkillTool
    // -------------------------------------------------------------------------

    @Test
    void loadSkillTool_unknownSkill_returnsError() {
        SkillRegistry registry = new SkillRegistry(new SkillLoader());
        ConversationContext ctx = new ConversationContext(
                AppConfig.builder().model("claude-sonnet-4-6").provider("anthropic").maxTokens(8192).build(),
                "base prompt");

        LoadSkillTool tool = new LoadSkillTool(registry, () -> ctx);
        ToolResult result = tool.execute("{\"name\":\"nonexistent\"}");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).contains("Unknown skill");
    }

    @Test
    void loadSkillTool_activatesSkillAndAppendsToSystemPrompt() throws IOException {
        // Create a real SKILL.md file
        Path skillDir = tempDir.resolve("commit");
        Files.createDirectories(skillDir);
        Path skillFile = skillDir.resolve("SKILL.md");
        Files.writeString(skillFile, """
                ---
                name: commit
                description: Generate commit message
                ---
                Generate a conventional commit message. $ARGUMENTS
                """);

        SkillLoader loader = new SkillLoader();
        SkillRegistry registry = new SkillRegistry(loader);
        registry.register(new Skill("commit", "Generate commit message", "", java.util.List.of(),
                "inline", "project", skillFile));

        ConversationContext ctx = new ConversationContext(
                AppConfig.builder().model("claude-sonnet-4-6").provider("anthropic").maxTokens(8192).build(),
                "base prompt");

        LoadSkillTool tool = new LoadSkillTool(registry, () -> ctx);
        ToolResult result = tool.execute("{\"name\":\"commit\",\"arguments\":\"fix auth bug\"}");

        assertThat(result.isSuccess()).isTrue();
        assertThat(ctx.getSystemPrompt()).contains("Generate a conventional commit message");
        assertThat(ctx.getSystemPrompt()).contains("fix auth bug");
        assertThat(ctx.getSystemPrompt()).startsWith("base prompt");
    }

    @Test
    void loadSkillTool_missingNameParam_returnsError() {
        SkillRegistry registry = new SkillRegistry(new SkillLoader());
        ConversationContext ctx = new ConversationContext(
                AppConfig.builder().model("claude-sonnet-4-6").provider("anthropic").maxTokens(8192).build(),
                "base");

        LoadSkillTool tool = new LoadSkillTool(registry, () -> ctx);
        ToolResult result = tool.execute("{}");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).contains("required");
    }

    @Test
    void loadSkillTool_isReadOnly() {
        LoadSkillTool tool = new LoadSkillTool(new SkillRegistry(new SkillLoader()),
                () -> new ConversationContext(
                        AppConfig.builder().model("m").provider("p").maxTokens(1).build(), ""));
        assertThat(tool.isReadOnly()).isTrue();
    }

    // -------------------------------------------------------------------------
    // ConversationContext.activateSkill
    // -------------------------------------------------------------------------

    @Test
    void activateSkill_appendsToSystemPrompt() {
        ConversationContext ctx = new ConversationContext(
                AppConfig.builder().model("m").provider("p").maxTokens(1).build(),
                "base prompt");

        ctx.activateSkill("## Skill instructions\nDo something.");

        assertThat(ctx.getSystemPrompt())
                .startsWith("base prompt")
                .contains("Skill instructions");
    }

    @Test
    void activateSkill_blankPrompt_doesNothing() {
        ConversationContext ctx = new ConversationContext(
                AppConfig.builder().model("m").provider("p").maxTokens(1).build(),
                "base prompt");

        ctx.activateSkill("   ");

        assertThat(ctx.getSystemPrompt()).isEqualTo("base prompt");
    }
}
