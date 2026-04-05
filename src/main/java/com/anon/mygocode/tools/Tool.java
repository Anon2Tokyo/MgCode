package com.anon.mygocode.tools;

import dev.langchain4j.agent.tool.ToolSpecification;

/**
 * Base interface for all agent tools.
 * Tools are the extension point for agent capabilities.
 * New tools can be added without modifying AgentLoop.
 */
public interface Tool {

    /** Unique tool name used by the LLM to invoke this tool. */
    String getName();

    /** Human-readable description for the LLM. */
    String getDescription();

    /**
     * Returns the JSON Schema for this tool's input parameters.
     * Used to build the ToolSpecification for the LLM API.
     */
    ToolSpecification getToolSpecification();

    /**
     * Executes the tool with the given JSON input.
     * @param inputJson raw JSON string from the LLM
     */
    ToolResult execute(String inputJson);

    /**
     * Whether this tool is read-only.
     * Read-only tools are auto-approved by PermissionChecker.
     */
    boolean isReadOnly();

    /**
     * Human-readable description of what this tool is currently doing.
     * Shown in terminal UI while the tool executes.
     * @param inputJson the tool's input
     * @return activity string, e.g. "Reading src/main/Main.java"
     */
    default String getActivityDescription(String inputJson) {
        return "Running " + getName();
    }
}
