package com.anon.mygocode.skills;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class SkillLoaderTest {

    @TempDir Path tempDir;

    private static final String COMMIT_SKILL = """
            ---
            name: commit
            description: Generate a conventional commit message
            when_to_use: When user wants to commit staged changes
            allowed_tools: [Bash, Read]
            context: inline
            ---
            Generate a conventional commit message for the staged changes.
            Run `git diff --staged` to see what changed.
            $ARGUMENTS
            """;

    private Path createSkill(String dirName, String content) throws IOException {
        Path skillDir = tempDir.resolve(dirName);
        Files.createDirectories(skillDir);
        Path skillFile = skillDir.resolve("SKILL.md");
        Files.writeString(skillFile, content);
        return skillFile;
    }

    // -------------------------------------------------------------------------
    // parse()
    // -------------------------------------------------------------------------

    @Test
    void parse_extractsNameAndDescription() throws IOException {
        Path skillFile = createSkill("commit", COMMIT_SKILL);
        Skill skill = new SkillLoader().parse(skillFile, "project");

        assertThat(skill.name()).isEqualTo("commit");
        assertThat(skill.description()).isEqualTo("Generate a conventional commit message");
        assertThat(skill.context()).isEqualTo("inline");
        assertThat(skill.source()).isEqualTo("project");
        assertThat(skill.skillFile()).isEqualTo(skillFile);
    }

    @Test
    void parse_allowedTools_parsed() throws IOException {
        Path skillFile = createSkill("commit", COMMIT_SKILL);
        Skill skill = new SkillLoader().parse(skillFile, "user");

        assertThat(skill.allowedTools()).containsExactly("Bash", "Read");
    }

    @Test
    void parse_missingName_fallsBackToDirName() throws IOException {
        String noName = """
                ---
                description: Some skill
                ---
                Body text.
                """;
        Path skillFile = createSkill("mything", noName);
        Skill skill = new SkillLoader().parse(skillFile, "user");

        assertThat(skill.name()).isEqualTo("mything");
    }

    @Test
    void parse_noFrontmatter_usesDefaults() throws IOException {
        Path skillDir = tempDir.resolve("plain");
        Files.createDirectories(skillDir);
        Path skillFile = skillDir.resolve("SKILL.md");
        Files.writeString(skillFile, "Just some instructions.");

        Skill skill = new SkillLoader().parse(skillFile, "project");
        assertThat(skill.name()).isEqualTo("plain");
        assertThat(skill.description()).isEmpty();
    }

    // -------------------------------------------------------------------------
    // loadPromptText()
    // -------------------------------------------------------------------------

    @Test
    void loadPromptText_extractsBody() throws IOException {
        Path skillFile = createSkill("commit", COMMIT_SKILL);
        String body = new SkillLoader().loadPromptText(skillFile, "");

        assertThat(body).contains("Generate a conventional commit message");
        assertThat(body).contains("git diff --staged");
        assertThat(body).doesNotContain("---");
    }

    @Test
    void loadPromptText_replacesArguments() throws IOException {
        Path skillFile = createSkill("commit", COMMIT_SKILL);
        String body = new SkillLoader().loadPromptText(skillFile, "fix auth bug");

        assertThat(body).contains("fix auth bug");
        assertThat(body).doesNotContain("$ARGUMENTS");
    }

    @Test
    void loadPromptText_nullArgs_removesPlaceholder() throws IOException {
        Path skillFile = createSkill("commit", COMMIT_SKILL);
        String body = new SkillLoader().loadPromptText(skillFile, null);

        assertThat(body).doesNotContain("$ARGUMENTS");
    }

    // -------------------------------------------------------------------------
    // loadAll()
    // -------------------------------------------------------------------------

    @Test
    void loadAll_emptyDirs_returnsEmpty() {
        List<Skill> skills = new SkillLoader().loadAll(tempDir, tempDir);
        assertThat(skills).isEmpty();
    }

    @Test
    void loadAll_projectOverridesUser() throws IOException {
        // User-level skill
        Path userSkills = tempDir.resolve("user/.mygocode/skills/commit");
        Files.createDirectories(userSkills);
        Files.writeString(userSkills.resolve("SKILL.md"),
                "---\nname: commit\ndescription: user version\n---\nuser body");

        // Project-level skill (same name)
        Path projectSkills = tempDir.resolve("project/.mygocode/skills/commit");
        Files.createDirectories(projectSkills);
        Files.writeString(projectSkills.resolve("SKILL.md"),
                "---\nname: commit\ndescription: project version\n---\nproject body");

        List<Skill> skills = new SkillLoader().loadAll(
                tempDir.resolve("project"),
                tempDir.resolve("user"));

        assertThat(skills).hasSize(1);
        assertThat(skills.get(0).description()).isEqualTo("project version");
        assertThat(skills.get(0).source()).isEqualTo("project");
    }

    @Test
    void loadAll_multipleSkills_loadsAll() throws IOException {
        for (String name : List.of("commit", "review", "test")) {
            Path skillDir = tempDir.resolve("proj/.mygocode/skills/" + name);
            Files.createDirectories(skillDir);
            Files.writeString(skillDir.resolve("SKILL.md"),
                    "---\nname: " + name + "\ndescription: " + name + " skill\n---\nbody");
        }

        List<Skill> skills = new SkillLoader().loadAll(
                tempDir.resolve("proj"), tempDir.resolve("nonexistent"));

        assertThat(skills).hasSize(3);
        assertThat(skills.stream().map(Skill::name))
                .containsExactlyInAnyOrder("commit", "review", "test");
    }
}
