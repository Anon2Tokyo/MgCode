package com.anon.mygocode.config;

import java.util.List;
import java.util.Map;

/**
 * Configuration for a single MCP (Model Context Protocol) server.
 * Loaded from the user's YAML config file under the mcp_servers key.
 */
public record McpServerConfig(
        /** Logical name for this server, used in logs. */
        String name,

        /** Command + arguments to launch the server process (STDIO transport). */
        List<String> command,

        /** Optional environment variables injected into the server process. */
        Map<String, String> env
) {
    public McpServerConfig {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("MCP server name is required");
        if (command == null || command.isEmpty()) throw new IllegalArgumentException("MCP server command is required");
        if (env == null) env = Map.of();
    }
}
