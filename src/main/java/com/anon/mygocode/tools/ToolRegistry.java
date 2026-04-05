package com.anon.mygocode.tools;

import dev.langchain4j.agent.tool.ToolSpecification;

import java.util.*;

/**
 * Registry for all available tools.
 * AgentLoop queries this registry for tool specifications and execution.
 * New tools are added here without touching AgentLoop.
 */
public class ToolRegistry {

    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public void register(Tool tool) {
        tools.put(tool.getName(), tool);
    }

    public Tool getTool(String name) {
        return tools.get(name);
    }

    public List<ToolSpecification> getToolSpecifications() {
        return tools.values().stream()
                .map(Tool::getToolSpecification)
                .toList();
    }

    public Collection<Tool> getAllTools() {
        return Collections.unmodifiableCollection(tools.values());
    }

    public boolean hasTools() {
        return !tools.isEmpty();
    }

    /**
     * Creates a ToolRegistry pre-loaded with all built-in tools.
     */
    public static ToolRegistry createDefault() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(new ReadTool());
        registry.register(new GlobTool());
        registry.register(new GrepTool());
        registry.register(new EditTool());
        registry.register(new WriteTool());
        registry.register(new BashTool());
        registry.register(new AskUserQuestionTool());
        return registry;
    }
}
