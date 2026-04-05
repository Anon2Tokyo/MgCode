package com.anon.mygocode.skills;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Discovers and parses SKILL.md files.
 *
 * Scan order (project overrides user):
 *   {cwd}/.mygocode/skills/{name}/SKILL.md   — project-level
 *   ~/.mygocode/skills/{name}/SKILL.md        — user-level
 *
 * Progressive disclosure: only frontmatter (name, description) is parsed at load time.
 * The full prompt body is read lazily via loadPromptText() when a skill is activated.
 */
public class SkillLoader {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class SkillFrontmatter {
        public String name;
        public String description;
        @JsonProperty("when_to_use") public String whenToUse = "";
        @JsonProperty("allowed_tools") public List<String> allowedTools = List.of();
        public String context = "inline";
    }

    /**
     * Scans project and user skill directories, returns all discovered skills.
     * Skills with the same name in project dir override user dir.
     */
    public List<Skill> loadAll(Path cwd, Path userHome) {
        List<Skill> skills = new ArrayList<>();

        Path userSkillsDir    = userHome.resolve(".mygocode/skills");
        Path projectSkillsDir = cwd.resolve(".mygocode/skills");

        // User-level first (lower priority)
        collectFrom(userSkillsDir, "user", skills);
        // Project-level second (overrides user)
        collectFrom(projectSkillsDir, "project", skills);

        return List.copyOf(skills);
    }

    /**
     * Lazily loads the full prompt body from SKILL.md.
     * Replaces $ARGUMENTS placeholder with provided args.
     */
    public String loadPromptText(Path skillFile, String arguments) throws IOException {
        String raw = Files.readString(skillFile);
        String body = extractBody(raw);
        if (arguments != null && !arguments.isBlank()) {
            body = body.replace("$ARGUMENTS", arguments);
        } else {
            body = body.replace("$ARGUMENTS", "");
        }
        return body.strip();
    }

    // -------------------------------------------------------------------------

    private void collectFrom(Path dir, String source, List<Skill> out) {
        if (!Files.isDirectory(dir)) return;

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                Path skillFile = entry.resolve("SKILL.md");
                if (Files.isRegularFile(skillFile)) {
                    try {
                        Skill skill = parse(skillFile, source);
                        // Remove any duplicate with same name (project overrides user)
                        out.removeIf(s -> s.name().equals(skill.name()));
                        out.add(skill);
                    } catch (IOException e) {
                        // Skip malformed SKILL.md silently
                    }
                }
            }
        } catch (IOException e) {
            // Directory not readable — skip
        }
    }

    Skill parse(Path skillFile, String source) throws IOException {
        String raw = Files.readString(skillFile);
        String frontmatter = extractFrontmatter(raw);

        SkillFrontmatter fm = YAML.readValue(frontmatter, SkillFrontmatter.class);

        // Fall back to directory name if name not in frontmatter
        String name = (fm.name != null && !fm.name.isBlank())
                ? fm.name
                : skillFile.getParent().getFileName().toString();

        return new Skill(
                name,
                fm.description != null ? fm.description : "",
                fm.whenToUse,
                fm.allowedTools,
                fm.context,
                source,
                skillFile
        );
    }

    private String extractFrontmatter(String raw) {
        // Format: ---\n<yaml>\n---\n<body>
        if (!raw.startsWith("---")) return "{}";
        int end = raw.indexOf("---", 3);
        if (end < 0) return "{}";
        return raw.substring(3, end).strip();
    }

    String extractBody(String raw) {
        if (!raw.startsWith("---")) return raw;
        int end = raw.indexOf("---", 3);
        if (end < 0) return raw;
        return raw.substring(end + 3).strip();
    }
}
