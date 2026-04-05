package com.anon.mygocode.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolParameters;
import dev.langchain4j.agent.tool.ToolSpecification;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Creates or overwrites a file with the given content.
 * Creates parent directories if they don't exist.
 */
public class WriteTool implements Tool {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String getName() { return "Write"; }

    @Override
    public String getDescription() {
        return "Creates or overwrites a file with the given content. Creates parent directories as needed.";
    }

    @Override
    @SuppressWarnings("deprecation")
    public ToolSpecification getToolSpecification() {
        ToolParameters params = ToolParameters.builder()
                .properties(Map.of(
                    "file_path", Map.of("type", "string", "description", "Path to file to create or overwrite"),
                    "content", Map.of("type", "string", "description", "Content to write to the file")
                ))
                .required(List.of("file_path", "content"))
                .build();
        return ToolSpecification.builder()
                .name(getName())
                .description(getDescription())
                .parameters(params)
                .build();
    }

    @Override
    public ToolResult execute(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            String filePath = input.get("file_path").asText();
            String content = input.get("content").asText();

            Path path = Path.of(filePath);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }

            Files.writeString(path, content);
            return ToolResult.success("Successfully wrote " + path.getFileName() + " (" + content.length() + " chars)");
        } catch (IOException e) {
            return ToolResult.error("Write failed: " + e.getMessage());
        } catch (Exception e) {
            return ToolResult.error("Invalid input: " + e.getMessage());
        }
    }

    @Override
    public boolean isReadOnly() { return false; }

    @Override
    public String getActivityDescription(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            return "Writing " + input.get("file_path").asText();
        } catch (Exception e) {
            return "Writing file";
        }
    }
}
