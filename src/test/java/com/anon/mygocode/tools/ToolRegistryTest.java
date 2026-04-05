package com.anon.mygocode.tools;

import dev.langchain4j.agent.tool.ToolSpecification;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ToolRegistryTest {

    @Test
    void register_and_getTool_works() {
        ToolRegistry registry = new ToolRegistry();
        Tool mockTool = createMockTool("read", true);
        registry.register(mockTool);
        assertThat(registry.getTool("read")).isSameAs(mockTool);
    }

    @Test
    void getTool_unknownName_returnsNull() {
        ToolRegistry registry = new ToolRegistry();
        assertThat(registry.getTool("nonexistent")).isNull();
    }

    @Test
    void getToolSpecifications_returnsAllRegisteredSpecs() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(createMockTool("read", true));
        registry.register(createMockTool("write", false));
        assertThat(registry.getToolSpecifications()).hasSize(2);
    }

    @Test
    void hasTools_emptyRegistry_returnsFalse() {
        assertThat(new ToolRegistry().hasTools()).isFalse();
    }

    @Test
    void hasTools_withRegisteredTool_returnsTrue() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(createMockTool("bash", false));
        assertThat(registry.hasTools()).isTrue();
    }

    private Tool createMockTool(String name, boolean readOnly) {
        return new Tool() {
            @Override public String getName() { return name; }
            @Override public String getDescription() { return "Test tool: " + name; }
            @Override public ToolSpecification getToolSpecification() {
                return ToolSpecification.builder().name(name).description(getDescription()).build();
            }
            @Override public ToolResult execute(String inputJson) { return ToolResult.success("ok"); }
            @Override public boolean isReadOnly() { return readOnly; }
        };
    }
}
