package com.anon.mygocode.skills;

import java.nio.file.Path;
import java.util.List;

/**
 * Represents a loaded skill (from SKILL.md).
 * promptText is NOT stored here — it is lazy-loaded by SkillLoader on demand.
 * This keeps the system prompt index lightweight.
 */
public record Skill(
        String name,
        String description,
        String whenToUse,
        List<String> allowedTools,
        String context,    // "inline" | "fork"
        String source,     // "project" | "user"
        Path skillFile     // path to SKILL.md — used for lazy prompt loading
) {
    public boolean isInline() {
        return !"fork".equalsIgnoreCase(context);
    }
}
