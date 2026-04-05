package com.anon.mygocode.mcp;

import com.anon.mygocode.tools.ToolResult;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.mcp.client.McpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class McpToolTest {

    @Mock McpClient client;

    private ToolSpecification spec;

    @BeforeEach
    void setUp() {
        spec = ToolSpecification.builder()
                .name("list_files")
                .description("List files in a directory")
                .build();
    }

    @Test
    void getName_returnsSpecName() {
        McpTool tool = new McpTool(client, spec, "filesystem");
        assertThat(tool.getName()).isEqualTo("list_files");
    }

    @Test
    void getDescription_returnsSpecDescription() {
        McpTool tool = new McpTool(client, spec, "filesystem");
        assertThat(tool.getDescription()).isEqualTo("List files in a directory");
    }

    @Test
    void getToolSpecification_returnsSameSpec() {
        McpTool tool = new McpTool(client, spec, "filesystem");
        assertThat(tool.getToolSpecification()).isSameAs(spec);
    }

    @Test
    void isReadOnly_returnsFalse() {
        McpTool tool = new McpTool(client, spec, "filesystem");
        assertThat(tool.isReadOnly()).isFalse();
    }

    @Test
    void getServerName_returnsServerName() {
        McpTool tool = new McpTool(client, spec, "my-server");
        assertThat(tool.getServerName()).isEqualTo("my-server");
    }

    @Test
    void execute_delegatesToClient_andReturnsSuccess() {
        when(client.executeTool(any())).thenReturn("[\"file1.txt\", \"file2.txt\"]");
        McpTool tool = new McpTool(client, spec, "filesystem");

        ToolResult result = tool.execute("{\"path\": \"/tmp\"}");

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getContent()).isEqualTo("[\"file1.txt\", \"file2.txt\"]");
    }

    @Test
    void execute_passesInputJsonAsArguments() {
        when(client.executeTool(any())).thenReturn("ok");
        McpTool tool = new McpTool(client, spec, "filesystem");
        String inputJson = "{\"path\": \"/home\"}";

        tool.execute(inputJson);

        ArgumentCaptor<ToolExecutionRequest> captor = ArgumentCaptor.forClass(ToolExecutionRequest.class);
        verify(client).executeTool(captor.capture());
        ToolExecutionRequest req = captor.getValue();
        assertThat(req.name()).isEqualTo("list_files");
        assertThat(req.arguments()).isEqualTo(inputJson);
    }

    @Test
    void execute_nullInput_usesEmptyJson() {
        when(client.executeTool(any())).thenReturn("ok");
        McpTool tool = new McpTool(client, spec, "filesystem");

        tool.execute(null);

        ArgumentCaptor<ToolExecutionRequest> captor = ArgumentCaptor.forClass(ToolExecutionRequest.class);
        verify(client).executeTool(captor.capture());
        assertThat(captor.getValue().arguments()).isEqualTo("{}");
    }

    @Test
    void execute_clientThrows_returnsError() {
        when(client.executeTool(any())).thenThrow(new RuntimeException("timeout"));
        McpTool tool = new McpTool(client, spec, "filesystem");

        ToolResult result = tool.execute("{}");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).contains("filesystem/list_files");
        assertThat(result.getContent()).contains("timeout");
    }

    @Test
    void getActivityDescription_includesServerAndToolName() {
        McpTool tool = new McpTool(client, spec, "github");
        assertThat(tool.getActivityDescription("{}")).contains("github").contains("list_files");
    }
}
