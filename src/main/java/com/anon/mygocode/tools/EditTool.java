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
 * Performs exact string replacement in a file.
 * old_string must appear exactly once in the file.
 */
public class EditTool implements Tool {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String getName() { return "Edit"; }

    @Override
    public String getDescription() {
        return "Replaces an exact string in a file. old_string must be unique in the file. " +
               "The file must have been read first.";
    }

    @Override
    @SuppressWarnings("deprecation")
    public ToolSpecification getToolSpecification() {
        ToolParameters params = ToolParameters.builder()
                .properties(Map.of(
                    "file_path", Map.of("type", "string", "description", "Path to file to edit"),
                    "old_string", Map.of("type", "string", "description", "Exact string to replace (must be unique)"),
                    "new_string", Map.of("type", "string", "description", "Replacement string")
                ))
                .required(List.of("file_path", "old_string", "new_string"))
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
            String oldString = input.get("old_string").asText();
            String newString = input.get("new_string").asText();

            Path path = Path.of(filePath);
            if (!Files.exists(path)) {
                return ToolResult.error("File not found: " + filePath);
            }

            String content = Files.readString(path);
            int count = countOccurrences(content, oldString);

            if (count == 0) {
                return ToolResult.error("old_string not found in file: " + filePath);
            }
            if (count > 1) {
                return ToolResult.error("old_string found " + count + " times (must be unique). Provide more context.");
            }

            String newContent = content.replace(oldString, newString);
            Files.writeString(path, newContent);

            return ToolResult.success("Successfully edited " + filePath);
        } catch (IOException e) {
            return ToolResult.error("Edit failed: " + e.getMessage());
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
            return "Editing " + input.get("file_path").asText();
        } catch (Exception e) {
            return "Editing file";
        }
    }

    private int countOccurrences(String text, String target) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(target, idx)) != -1) {
            count++;
            idx += target.length();
        }
        return count;
    }
}
