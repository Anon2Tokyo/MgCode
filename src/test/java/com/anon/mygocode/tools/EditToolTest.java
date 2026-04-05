package com.anon.mygocode.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

class EditToolTest {

    private final EditTool tool = new EditTool();

    @Test
    void execute_uniqueString_replacesSuccessfully(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("test.java");
        Files.writeString(file, "public class Foo { int x = 1; }");

        ToolResult result = tool.execute(buildInput(file, "int x = 1;", "int x = 42;"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(Files.readString(file)).contains("int x = 42;");
    }

    @Test
    void execute_stringNotFound_returnsError(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("test.java");
        Files.writeString(file, "public class Foo {}");

        ToolResult result = tool.execute(buildInput(file, "nothere", "replacement"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).contains("not found");
    }

    @Test
    void execute_duplicateString_returnsError(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("test.java");
        Files.writeString(file, "foo foo");

        ToolResult result = tool.execute(buildInput(file, "foo", "bar"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).contains("2 times");
    }

    @Test
    void isReadOnly_returnsFalse() {
        assertThat(tool.isReadOnly()).isFalse();
    }

    private String buildInput(Path file, String oldStr, String newStr) {
        String path = file.toString().replace("\\", "\\\\");
        return String.format("{\"file_path\":\"%s\",\"old_string\":\"%s\",\"new_string\":\"%s\"}",
                path, oldStr, newStr);
    }
}
