package com.anon.mygocode.mcp;

import com.anon.mygocode.config.McpServerConfig;
import com.anon.mygocode.tools.Tool;
import com.anon.mygocode.tools.ToolRegistry;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.mcp.client.McpClient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class McpManagerTest {

    // -------------------------------------------------------------------------
    // discoverAndRegister()
    // -------------------------------------------------------------------------

    @Test
    void discoverAndRegister_noServers_registersNothing() {
        McpManager manager = new McpManager(List.of());
        ToolRegistry registry = new ToolRegistry();

        int count = manager.discoverAndRegister(registry);

        assertThat(count).isZero();
        assertThat(registry.getAllTools()).isEmpty();
    }

    @Test
    void discoverAndRegister_singleServer_registersAllTools() {
        McpClient client = mock(McpClient.class);
        ToolSpecification spec1 = ToolSpecification.builder().name("list_files").description("List files").build();
        ToolSpecification spec2 = ToolSpecification.builder().name("read_file").description("Read a file").build();
        when(client.listTools()).thenReturn(List.of(spec1, spec2));

        McpServerConfig config = new McpServerConfig("fs", List.of("npx", "server-fs"), Map.of());
        McpManager manager = new McpManager(List.of(config), cfg -> client);
        ToolRegistry registry = new ToolRegistry();

        int count = manager.discoverAndRegister(registry);

        assertThat(count).isEqualTo(2);
        assertThat(registry.getTool("list_files")).isInstanceOf(McpTool.class);
        assertThat(registry.getTool("read_file")).isInstanceOf(McpTool.class);
    }

    @Test
    void discoverAndRegister_multipleServers_allRegistered() {
        McpClient client1 = mock(McpClient.class);
        McpClient client2 = mock(McpClient.class);
        when(client1.listTools()).thenReturn(List.of(
                ToolSpecification.builder().name("tool_a").build()));
        when(client2.listTools()).thenReturn(List.of(
                ToolSpecification.builder().name("tool_b").build(),
                ToolSpecification.builder().name("tool_c").build()));

        List<McpServerConfig> configs = List.of(
                new McpServerConfig("server1", List.of("cmd1"), Map.of()),
                new McpServerConfig("server2", List.of("cmd2"), Map.of()));

        List<McpClient> mockClients = List.of(client1, client2);
        int[] idx = {0};
        McpManager manager = new McpManager(configs, cfg -> mockClients.get(idx[0]++));
        ToolRegistry registry = new ToolRegistry();

        int count = manager.discoverAndRegister(registry);

        assertThat(count).isEqualTo(3);
        assertThat(registry.getTool("tool_a")).isNotNull();
        assertThat(registry.getTool("tool_b")).isNotNull();
        assertThat(registry.getTool("tool_c")).isNotNull();
    }

    @Test
    void discoverAndRegister_serverFails_otherServerStillRegistered() {
        McpClient goodClient = mock(McpClient.class);
        when(goodClient.listTools()).thenReturn(List.of(
                ToolSpecification.builder().name("good_tool").build()));

        List<McpServerConfig> configs = List.of(
                new McpServerConfig("bad", List.of("cmd-bad"), Map.of()),
                new McpServerConfig("good", List.of("cmd-good"), Map.of()));

        McpManager manager = new McpManager(configs, cfg -> {
            if ("bad".equals(cfg.name())) throw new RuntimeException("connection refused");
            return goodClient;
        });
        ToolRegistry registry = new ToolRegistry();

        int count = manager.discoverAndRegister(registry);

        assertThat(count).isEqualTo(1);
        assertThat(registry.getTool("good_tool")).isNotNull();
    }

    @Test
    void discoverAndRegister_mcpToolHasCorrectServerName() {
        McpClient client = mock(McpClient.class);
        when(client.listTools()).thenReturn(List.of(
                ToolSpecification.builder().name("my_tool").build()));

        McpServerConfig config = new McpServerConfig("my-server", List.of("cmd"), Map.of());
        McpManager manager = new McpManager(List.of(config), cfg -> client);
        ToolRegistry registry = new ToolRegistry();
        manager.discoverAndRegister(registry);

        Tool tool = registry.getTool("my_tool");
        assertThat(tool).isInstanceOf(McpTool.class);
        assertThat(((McpTool) tool).getServerName()).isEqualTo("my-server");
    }

    // -------------------------------------------------------------------------
    // close()
    // -------------------------------------------------------------------------

    @Test
    void close_closesAllClients() throws Exception {
        McpClient client1 = mock(McpClient.class);
        McpClient client2 = mock(McpClient.class);
        when(client1.listTools()).thenReturn(List.of());
        when(client2.listTools()).thenReturn(List.of());

        List<McpServerConfig> configs = List.of(
                new McpServerConfig("s1", List.of("c1"), Map.of()),
                new McpServerConfig("s2", List.of("c2"), Map.of()));

        List<McpClient> mockClients = List.of(client1, client2);
        int[] idx = {0};
        McpManager manager = new McpManager(configs, cfg -> mockClients.get(idx[0]++));
        manager.discoverAndRegister(new ToolRegistry());

        manager.close();

        verify(client1).close();
        verify(client2).close();
    }

    @Test
    void close_clientThrowsOnClose_doesNotPropagateException() throws Exception {
        McpClient client = mock(McpClient.class);
        when(client.listTools()).thenReturn(List.of());
        doThrow(new RuntimeException("close failed")).when(client).close();

        McpServerConfig config = new McpServerConfig("s", List.of("c"), Map.of());
        McpManager manager = new McpManager(List.of(config), cfg -> client);
        manager.discoverAndRegister(new ToolRegistry());

        // Should not throw
        manager.close();
    }
}
