package com.anon.mygocode.skills;

import com.anon.mygocode.engine.ConversationContext;
import com.anon.mygocode.tools.Tool;
import com.anon.mygocode.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Progressive disclosure tool: the model calls this to activate a skill by name.
 *
 * The system prompt only contains a lightweight skills index (name + description).
 * When the model decides a skill is needed, it calls load_skill(name) —
 * the full skill prompt is then appended to the system prompt for the remainder
 * of the conversation.
 *
 * User-driven path (/commit args) bypasses this tool via SlashCommandHandler directly.
 */
public class LoadSkillTool implements Tool {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SkillRegistry registry;
    private final Supplier<ConversationContext> contextProvider;

    public LoadSkillTool(SkillRegistry registry, Supplier<ConversationContext> contextProvider) {
        this.registry = registry;
        this.contextProvider = contextProvider;
    }

    @Override
    public String getName() {
        return "load_skill";
    }

    @Override
    public String getDescription() {
        return "Activate a skill by name to get detailed instructions for a specific task. " +
               "Call this when a skill matches the user's request.";
    }

    @Override
    public ToolSpecification getToolSpecification() {
        JsonObjectSchema parameters = JsonObjectSchema.builder()
                .addStringProperty("name", "The skill name to activate (e.g. commit, review)")
                .addStringProperty("arguments", "Optional arguments passed to the skill (replaces $ARGUMENTS)")
                .required("name")
                .build();
        return ToolSpecification.builder()
                .name(getName())
                .description(getDescription())
                .parameters(parameters)
                .build();
    }

    @Override
    public ToolResult execute(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            String name = input.has("name") ? input.get("name").asText() : null;
            String args = input.has("arguments") ? input.get("arguments").asText("") : "";

            if (name == null || name.isBlank()) {
                return ToolResult.error("Parameter 'name' is required.");
            }

            Optional<Skill> skill = registry.find(name.trim());
            if (skill.isEmpty()) {
                String available = registry.getAll().stream()
                        .map(Skill::name).toList().toString();
                return ToolResult.error("Unknown skill: '" + name + "'. Available: " + available);
            }

            String prompt = registry.getLoader().loadPromptText(skill.get().skillFile(), args);
            contextProvider.get().activateSkill(prompt);
            return ToolResult.success("Skill '" + name + "' activated.");

        } catch (IOException e) {
            return ToolResult.error("Failed to load skill: " + e.getMessage());
        }
    }

    @Override
    public boolean isReadOnly() {
        // No filesystem writes — modifies only in-memory system prompt
        return true;
    }

    @Override
    public String getActivityDescription(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            return "Loading skill: " + input.path("name").asText("?");
        } catch (Exception e) {
            return "Loading skill";
        }
    }
}
