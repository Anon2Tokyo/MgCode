package com.anon.mygocode.permissions;

import com.anon.mygocode.tools.Tool;
import com.anon.mygocode.tools.ToolResult;
import dev.langchain4j.agent.tool.ToolSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for DefaultPermissionChecker.
 * Uses mock tools and a mock prompter for full isolation.
 */
class PermissionCheckerTest {

    // --- Stub tools for testing ---

    static Tool readOnlyTool(String name) {
        return new Tool() {
            public String getName() { return name; }
            public String getDescription() { return "Read-only tool: " + name; }
            public ToolSpecification getToolSpecification() { return null; }
            public ToolResult execute(String inputJson) { return ToolResult.success("ok"); }
            public boolean isReadOnly() { return true; }
        };
    }

    static Tool writeTool(String name) {
        return new Tool() {
            public String getName() { return name; }
            public String getDescription() { return "Write tool: " + name; }
            public ToolSpecification getToolSpecification() { return null; }
            public ToolResult execute(String inputJson) { return ToolResult.success("ok"); }
            public boolean isReadOnly() { return false; }
        };
    }

    // --- Tests ---

    @Test
    void readOnlyToolIsAutoAllowed() {
        // Prompter should never be called for read-only tools
        UserPrompter neverCalled = (name, desc, input) -> {
            throw new AssertionError("Prompter should not be called for read-only tools");
        };
        DefaultPermissionChecker checker = new DefaultPermissionChecker(neverCalled);

        boolean allowed = checker.check(readOnlyTool("read_file"), "{}");

        assertThat(allowed).isTrue();
    }

    @Test
    void readOnlyToolReturnsAllow() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> { throw new AssertionError(); });

        PermissionDecision decision = checker.checkWithDecision(readOnlyTool("glob"), "{}");

        assertThat(decision).isEqualTo(PermissionDecision.ALLOW);
    }

    @Test
    void writeToolWithYesResponseIsAllowed() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "y");

        boolean allowed = checker.check(writeTool("bash"), "{\"command\":\"ls\"}");

        assertThat(allowed).isTrue();
    }

    @Test
    void writeToolWithNoResponseIsDenied() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "n");

        boolean allowed = checker.check(writeTool("write_file"), "{}");

        assertThat(allowed).isFalse();
    }

    @Test
    void writeToolWithAlwaysResponseIsAllowedAndAddsToList() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "a");

        boolean allowed = checker.check(writeTool("bash"), "{\"command\":\"echo hi\"}");

        assertThat(allowed).isTrue();
        assertThat(checker.getAlwaysAllow()).contains("bash");
    }

    @Test
    void toolInAlwaysAllowListIsAutoAllowed() {
        // First call: user says 'a', adds to list
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "a");
        checker.check(writeTool("bash"), "{}");

        // Second call: prompter must NOT be called again
        DefaultPermissionChecker checkerNoPrompt = new DefaultPermissionChecker(
                (name, desc, input) -> {
                    throw new AssertionError("Should not prompt for alwaysAllow tool");
                });
        // Transfer alwaysAllow state manually
        checkerNoPrompt.addAlwaysAllow("bash");

        boolean allowed = checkerNoPrompt.check(writeTool("bash"), "{}");

        assertThat(allowed).isTrue();
    }

    @Test
    void addAlwaysAllowPreventsFuturePrompts() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> {
                    throw new AssertionError("Should not prompt after addAlwaysAllow");
                });
        checker.addAlwaysAllow("write_file");

        boolean allowed = checker.check(writeTool("write_file"), "{}");

        assertThat(allowed).isTrue();
    }

    @Test
    void writeToolWithNullResponseIsDenied() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> null);

        boolean allowed = checker.check(writeTool("edit"), "{}");

        assertThat(allowed).isFalse();
    }

    @Test
    void writeToolWithUnknownResponseIsDenied() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "maybe");

        boolean allowed = checker.check(writeTool("edit"), "{}");

        assertThat(allowed).isFalse();
    }

    @Test
    void prompterReceivesCorrectArguments() {
        String[] capturedName = new String[1];
        String[] capturedDesc = new String[1];
        String[] capturedInput = new String[1];

        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> {
                    capturedName[0] = name;
                    capturedDesc[0] = desc;
                    capturedInput[0] = input;
                    return "n";
                });

        Tool tool = writeTool("bash");
        checker.check(tool, "{\"command\":\"rm -rf\"}");

        assertThat(capturedName[0]).isEqualTo("bash");
        assertThat(capturedDesc[0]).isEqualTo("Write tool: bash");
        assertThat(capturedInput[0]).isEqualTo("{\"command\":\"rm -rf\"}");
    }

    @Test
    void alwaysAllowListStartsEmpty() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "y");

        assertThat(checker.getAlwaysAllow()).isEmpty();
    }

    @Test
    void multipleToolsCanBeAddedToAlwaysAllowList() {
        DefaultPermissionChecker checker = new DefaultPermissionChecker(
                (name, desc, input) -> "a");

        checker.check(writeTool("bash"), "{}");
        checker.check(writeTool("write_file"), "{}");
        checker.check(writeTool("edit_file"), "{}");

        assertThat(checker.getAlwaysAllow())
                .containsExactlyInAnyOrder("bash", "write_file", "edit_file");
    }
}
