package com.anon.mygocode.mcp;

import com.anon.mygocode.config.McpServerConfig;
import com.anon.mygocode.tools.ToolRegistry;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Manages the lifecycle of all configured MCP server connections.
 *
 * On startup, McpManager connects to each configured server (STDIO transport),
 * discovers its tools via tools/list, and registers them in the ToolRegistry
 * as McpTool instances. The AgentLoop then treats them like any other tool.
 *
 * McpManager is AutoCloseable: call close() on shutdown to terminate
 * all server processes cleanly.
 */
public class McpManager implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(McpManager.class);

    private final List<McpServerConfig> configs;
    private final Function<McpServerConfig, McpClient> clientFactory;
    private final List<McpClient> clients = new ArrayList<>();

    /** Production constructor: uses the real DefaultMcpClient + StdioMcpTransport. */
    public McpManager(List<McpServerConfig> configs) {
        this(configs, McpManager::buildDefaultClient);
    }

    /** Test constructor: inject a custom factory to supply mock clients. */
    McpManager(List<McpServerConfig> configs, Function<McpServerConfig, McpClient> clientFactory) {
        this.configs = configs;
        this.clientFactory = clientFactory;
    }

    /**
     * Connects to all configured MCP servers, discovers their tools,
     * and registers a McpTool for each discovered tool in the registry.
     *
     * Failures on individual servers are logged and skipped — other servers
     * and built-in tools continue to work normally.
     *
     * @param registry the ToolRegistry to register discovered tools into
     * @return total number of tools registered across all servers
     */
    public int discoverAndRegister(ToolRegistry registry) {
        int total = 0;
        for (McpServerConfig config : configs) {
            try {
                McpClient client = clientFactory.apply(config);
                clients.add(client);
                List<ToolSpecification> tools = client.listTools();
                for (ToolSpecification spec : tools) {
                    registry.register(new McpTool(client, spec, config.name()));
                    total++;
                }
                log.info("MCP server '{}': registered {} tool(s)", config.name(), tools.size());
            } catch (Exception e) {
                log.warn("MCP server '{}': failed to connect — {}", config.name(), e.getMessage());
            }
        }
        return total;
    }

    @Override
    public void close() {
        for (McpClient client : clients) {
            try {
                client.close();
            } catch (Exception e) {
                log.debug("Error closing MCP client: {}", e.getMessage());
            }
        }
        clients.clear();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private static McpClient buildDefaultClient(McpServerConfig config) {
        Map<String, String> env = config.env() != null ? config.env() : Map.of();
        StdioMcpTransport transport = new StdioMcpTransport.Builder()
                .command(config.command())
                .environment(env)
                .build();
        return new DefaultMcpClient.Builder()
                .transport(transport)
                .clientName("mygo-code")
                .clientVersion("1.0")
                .toolExecutionTimeout(Duration.ofSeconds(30))
                .build();
    }
}
