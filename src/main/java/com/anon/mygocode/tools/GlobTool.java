package com.anon.mygocode.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolParameters;
import dev.langchain4j.agent.tool.ToolSpecification;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Finds files matching a glob pattern.
 * Results sorted by last modification time (most recent first).
 */
public class GlobTool implements Tool {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RESULTS = 100;

    @Override
    public String getName() { return "Glob"; }

    @Override
    public String getDescription() {
        return "Finds files matching a glob pattern. Returns file paths sorted by modification time. " +
               "Example patterns: '**/*.java', 'src/**/*.xml'";
    }

    @Override
    @SuppressWarnings("deprecation")
    public ToolSpecification getToolSpecification() {
        ToolParameters params = ToolParameters.builder()
                .properties(Map.of(
                    "pattern", Map.of("type", "string", "description", "Glob pattern to match"),
                    "path", Map.of("type", "string", "description", "Base directory to search in (default: current dir)")
                ))
                .required(List.of("pattern"))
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
            String pattern = input.get("pattern").asText();
            String basePath = input.has("path") ? input.get("path").asText() : System.getProperty("user.dir");

            Path base = Path.of(basePath);
            PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);

            List<Path> matches = new ArrayList<>();
            Files.walkFileTree(base, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    Path relative = base.relativize(file);
                    if (matcher.matches(relative) || matcher.matches(file.getFileName())) {
                        matches.add(file);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });

            // Sort by modification time, most recent first
            matches.sort((a, b) -> {
                try {
                    return Files.getLastModifiedTime(b).compareTo(Files.getLastModifiedTime(a));
                } catch (IOException e) {
                    return 0;
                }
            });

            List<Path> limited = matches.stream().limit(MAX_RESULTS).collect(Collectors.toList());
            if (limited.isEmpty()) {
                return ToolResult.success("No files found matching: " + pattern);
            }

            String result = limited.stream()
                    .map(Path::toString)
                    .collect(Collectors.joining("\n"));
            return ToolResult.success(result);

        } catch (Exception e) {
            return ToolResult.error("Glob search failed: " + e.getMessage());
        }
    }

    @Override
    public boolean isReadOnly() { return true; }

    @Override
    public String getActivityDescription(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            return "Searching files: " + input.get("pattern").asText();
        } catch (Exception e) {
            return "Searching files";
        }
    }
}
