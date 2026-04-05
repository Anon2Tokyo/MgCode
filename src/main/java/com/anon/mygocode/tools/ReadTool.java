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
 * Reads a file from the local filesystem.
 * Supports optional line offset and limit for large files.
 * Lines longer than 2000 chars are truncated.
 */
public class ReadTool implements Tool {

    private static final int MAX_LINES = 2000;
    private static final int MAX_LINE_LENGTH = 2000;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String getName() { return "Read"; }

    @Override
    public String getDescription() {
        return "Reads a file from the local filesystem. Returns file content with line numbers. " +
               "Supports offset and limit for large files.";
    }

    @Override
    @SuppressWarnings("deprecation")
    public ToolSpecification getToolSpecification() {
        ToolParameters params = ToolParameters.builder()
                .properties(Map.of(
                    "file_path", Map.of("type", "string", "description", "Absolute path to the file"),
                    "offset", Map.of("type", "integer", "description", "Line number to start reading from (1-indexed)"),
                    "limit", Map.of("type", "integer", "description", "Number of lines to read")
                ))
                .required(List.of("file_path"))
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
            int offset = input.has("offset") ? input.get("offset").asInt(1) : 1;
            int limit = input.has("limit") ? input.get("limit").asInt(MAX_LINES) : MAX_LINES;

            Path path = Path.of(filePath);
            if (!Files.exists(path)) {
                return ToolResult.error("File not found: " + filePath);
            }
            if (Files.isDirectory(path)) {
                return ToolResult.error("Path is a directory, not a file: " + filePath);
            }

            List<String> allLines = Files.readAllLines(path);
            int fromLine = Math.max(1, offset);
            int toLine = Math.min(allLines.size(), fromLine + limit - 1);

            StringBuilder sb = new StringBuilder();
            for (int i = fromLine; i <= toLine; i++) {
                String line = allLines.get(i - 1);
                if (line.length() > MAX_LINE_LENGTH) {
                    line = line.substring(0, MAX_LINE_LENGTH) + " [truncated]";
                }
                sb.append(String.format("%6d\t%s%n", i, line));
            }

            return ToolResult.success(sb.toString());
        } catch (IOException e) {
            return ToolResult.error("Failed to read file: " + e.getMessage());
        } catch (Exception e) {
            return ToolResult.error("Invalid input: " + e.getMessage());
        }
    }

    @Override
    public boolean isReadOnly() { return true; }

    @Override
    public String getActivityDescription(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            return "Reading " + input.get("file_path").asText();
        } catch (Exception e) {
            return "Reading file";
        }
    }
}
