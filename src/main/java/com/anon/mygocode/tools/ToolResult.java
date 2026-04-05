package com.anon.mygocode.tools;

import lombok.Builder;
import lombok.Getter;

/**
 * Result of a tool execution.
 * Contains the full content returned to the LLM and a human-readable summary for the terminal.
 */
@Getter
@Builder
public class ToolResult {

    /** Full content returned to the LLM as the tool result. */
    private final String content;

    /** Short summary for terminal display (first line or truncated). */
    private final String summary;

    /** Whether the tool executed successfully. */
    private final boolean success;

    public static ToolResult success(String content) {
        String summary = content.length() > 100 ? content.substring(0, 100) + "..." : content;
        return ToolResult.builder()
                .content(content)
                .summary(summary)
                .success(true)
                .build();
    }

    public static ToolResult error(String errorMessage) {
        return ToolResult.builder()
                .content("Error: " + errorMessage)
                .summary("Error: " + errorMessage)
                .success(false)
                .build();
    }
}
