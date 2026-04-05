package com.anon.mygocode.context;

import com.anon.mygocode.config.AppConfig;
import java.time.LocalDate;

/**
 * Builds the system prompt in segments.
 * Each segment can be toggled independently.
 * New capabilities (skills, memory) attach via additional segments — loop never changes.
 */
public class SystemPromptBuilder {

    private final AppConfig config;
    private String memoryIndex = null;   // KAIROS MEMORY.md content
    private String skillsSection = null; // loaded skill prompt (legacy full inject)
    private String skillIndex = null;    // lightweight index for progressive disclosure

    public SystemPromptBuilder(AppConfig config) {
        this.config = config;
    }

    public SystemPromptBuilder withMemory(String memoryContent) {
        this.memoryIndex = memoryContent;
        return this;
    }

    public SystemPromptBuilder withSkill(String skillPrompt) {
        this.skillsSection = skillPrompt;
        return this;
    }

    /**
     * Injects a lightweight skills index into the system prompt.
     * Only name + description per skill — full prompts are loaded on demand via LoadSkillTool.
     */
    public SystemPromptBuilder withSkillIndex(String index) {
        this.skillIndex = index;
        return this;
    }

    public String build() {
        StringBuilder sb = new StringBuilder();
        sb.append(introSection());
        sb.append(environmentSection());
        sb.append(doingTasksSection());
        sb.append(usingToolsSection());
        sb.append(toneSection());
        if (memoryIndex != null) sb.append(memorySection());
        if (skillIndex != null) sb.append(skillIndexSection());
        if (skillsSection != null) sb.append(skillsSection);
        return sb.toString().trim();
    }

    private String introSection() {
        return """
            You are mygo-code, an AI coding assistant running in an interactive terminal.
            You have access to tools for reading files, searching code, editing files, and running commands.
            """;
    }

    private String environmentSection() {
        return """

            # Environment
            - Working directory: %s
            - Date: %s
            - Model: %s
            """.formatted(
                System.getProperty("user.dir"),
                LocalDate.now(),
                config.getModel()
        );
    }

    private String doingTasksSection() {
        return """

            # Guidelines
            - Be concise and precise. Avoid unnecessary explanation.
            - For file modifications, prefer targeted edits over full rewrites.
            - Always read a file before editing it.
            - When a command fails, diagnose the root cause — do not retry blindly.
            - Do not create files unless necessary. Prefer editing existing files.
            - Do not add comments, docstrings, or type annotations to code you didn't change.
            """;
    }

    private String usingToolsSection() {
        return """

            # Tool Usage
            - Use Read instead of Bash cat/head/tail.
            - Use Glob for file discovery, Grep for content search.
            - Use Edit for targeted replacements, Write only for new files.
            - Reserve Bash for operations that dedicated tools cannot handle.
            """;
    }

    private String toneSection() {
        return """

            # Tone
            - Output text in plain language, no emojis unless asked.
            - Keep responses short. Show code/diffs instead of explaining them.
            """;
    }

    private String memorySection() {
        return """

            # Memory (KAIROS)
            %s
            """.formatted(memoryIndex);
    }

    private String skillIndexSection() {
        return """

            # Available Skills
            Use the load_skill tool to activate a skill before starting a skill-specific task.
            %s
            """.formatted(skillIndex);
    }
}
