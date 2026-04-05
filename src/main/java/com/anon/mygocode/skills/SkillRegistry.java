package com.anon.mygocode.skills;

import java.util.*;

/**
 * Holds all discovered skills and provides the lightweight index
 * injected into the system prompt (progressive disclosure).
 *
 * Full prompt text is NOT stored here — SkillLoader loads it lazily on activation.
 */
public class SkillRegistry {

    private final Map<String, Skill> skills = new LinkedHashMap<>();
    private final SkillLoader loader;

    public SkillRegistry(SkillLoader loader) {
        this.loader = loader;
    }

    public void register(Skill skill) {
        skills.put(skill.name(), skill);
    }

    public void registerAll(List<Skill> skillList) {
        skillList.forEach(this::register);
    }

    public Optional<Skill> find(String name) {
        return Optional.ofNullable(skills.get(name));
    }

    public Collection<Skill> getAll() {
        return Collections.unmodifiableCollection(skills.values());
    }

    public boolean isEmpty() {
        return skills.isEmpty();
    }

    /**
     * Builds the lightweight index for the system prompt.
     * Only name + description — no prompt body.
     *
     * Example output:
     *   commit   — generate a conventional commit message
     *   review   — review code changes without modifying files
     */
    public String buildIndex() {
        if (skills.isEmpty()) return "(no skills available)";
        StringBuilder sb = new StringBuilder();
        for (Skill s : skills.values()) {
            sb.append(String.format("  %-12s — %s%n", s.name(), s.description()));
        }
        return sb.toString().stripTrailing();
    }

    public SkillLoader getLoader() {
        return loader;
    }
}
