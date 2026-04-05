package com.anon.mygocode.mcp;

import com.anon.mygocode.tools.Tool;
import com.anon.mygocode.tools.ToolResult;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.mcp.client.McpClient;

import java.util.UUID;

/**
 * Wraps a single tool discovered from an MCP server.
 * Delegates execution to the MCP client over the transport (e.g. STDIO).
 */
public class McpTool implements Tool {

    private final McpClient client;
    private final ToolSpecification spec;
    private final String serverName;

    public McpTool(McpClient client, ToolSpecification spec, String serverName) {
        this.client = client;
        this.spec = spec;
        this.serverName = serverName;
    }

    @Override
    public String getName() {
        return spec.name();
    }

    @Override
    public String getDescription() {
        return spec.description() != null ? spec.description() : "";
    }

    @Override
    public ToolSpecification getToolSpecification() {
        return spec;
    }

    @Override
    public ToolResult execute(String inputJson) {
        try {
            ToolExecutionRequest request = ToolExecutionRequest.builder()
                    .id(UUID.randomUUID().toString())
                    .name(spec.name())
                    .arguments(inputJson != null ? inputJson : "{}")
                    .build();
            String result = client.executeTool(request);
            return ToolResult.success(result != null ? result : "");
        } catch (Exception e) {
            return ToolResult.error("[" + serverName + "/" + spec.name() + "] " + e.getMessage());
        }
    }

    @Override
    public boolean isReadOnly() {
        // MCP tools are external — assume mutable by default.
        return false;
    }

    @Override
    public String getActivityDescription(String inputJson) {
        return "MCP " + serverName + ": " + spec.name();
    }

    /** The MCP server this tool belongs to (for diagnostics). */
    public String getServerName() {
        return serverName;
    }
}
