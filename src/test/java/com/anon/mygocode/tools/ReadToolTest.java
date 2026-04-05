package com.anon.mygocode.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

class ReadToolTest {

    private final ReadTool tool = new ReadTool();

    @Test
    void execute_existingFile_returnsContentWithLineNumbers(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("test.txt");
        Files.writeString(file, "line1\nline2\nline3");

        ToolResult result = tool.execute("{\"file_path\": \"" + file.toString().replace("\\", "\\\\") + "\"}");

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getContent()).contains("line1").contains("line2").contains("line3");
    }

    @Test
    void execute_nonExistentFile_returnsError() {
        ToolResult result = tool.execute("{\"file_path\": \"/nonexistent/path/file.txt\"}");
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).contains("Error");
    }

    @Test
    void execute_withOffsetAndLimit_returnsSubset(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("test.txt");
        Files.writeString(file, "line1\nline2\nline3\nline4\nline5");

        ToolResult result = tool.execute("{\"file_path\": \"" + file.toString().replace("\\", "\\\\") + "\", \"offset\": 2, \"limit\": 2}");

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getContent()).contains("line2").contains("line3");
        assertThat(result.getContent()).doesNotContain("line1");
    }

    @Test
    void isReadOnly_returnsTrue() {
        assertThat(tool.isReadOnly()).isTrue();
    }
}
