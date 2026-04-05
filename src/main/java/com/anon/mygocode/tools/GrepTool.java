package com.anon.mygocode.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolParameters;
import dev.langchain4j.agent.tool.ToolSpecification;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Collectors;

/**
 * Searches file contents using regex patterns.
 * Attempts to use ripgrep (rg) for performance; falls back to pure Java regex.
 */
public class GrepTool implements Tool {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final boolean RG_AVAILABLE = isRgAvailable();

    @Override
    public String getName() { return "Grep"; }

    @Override
    public String getDescription() {
        return "Searches file contents using regex patterns. Returns matching file paths or content lines. " +
               "Supports glob file filter and case-insensitive search.";
    }

    @Override
    @SuppressWarnings("deprecation")
    public ToolSpecification getToolSpecification() {
        ToolParameters params = ToolParameters.builder()
                .properties(Map.of(
                    "pattern", Map.of("type", "string", "description", "Regex pattern to search for"),
                    "path", Map.of("type", "string", "description", "Directory to search in (default: current dir)"),
                    "glob", Map.of("type", "string", "description", "File glob filter, e.g. '*.java'"),
                    "output_mode", Map.of("type", "string", "description", "'files_with_matches' (default) or 'content'"),
                    "case_insensitive", Map.of("type", "boolean", "description", "Case insensitive search")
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
            String searchPath = input.has("path") ? input.get("path").asText() : System.getProperty("user.dir");
            String glob = input.has("glob") ? input.get("glob").asText() : null;
            String outputMode = input.has("output_mode") ? input.get("output_mode").asText() : "files_with_matches";
            boolean caseInsensitive = input.has("case_insensitive") && input.get("case_insensitive").asBoolean();

            if (RG_AVAILABLE) {
                return executeWithRg(pattern, searchPath, glob, outputMode, caseInsensitive);
            } else {
                return executeWithJava(pattern, searchPath, glob, outputMode, caseInsensitive);
            }
        } catch (Exception e) {
            return ToolResult.error("Grep failed: " + e.getMessage());
        }
    }

    private ToolResult executeWithRg(String pattern, String path, String glob,
                                      String outputMode, boolean caseInsensitive) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("rg", "--no-heading"));
        if (caseInsensitive) cmd.add("-i");
        if ("files_with_matches".equals(outputMode)) cmd.add("-l");
        if (glob != null) { cmd.add("-g"); cmd.add(glob); }
        cmd.add(pattern);
        cmd.add(path);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process proc = pb.start();
        String output = new String(proc.getInputStream().readAllBytes());
        proc.waitFor();

        return output.isBlank()
                ? ToolResult.success("No matches found for: " + pattern)
                : ToolResult.success(output.trim());
    }

    private ToolResult executeWithJava(String pattern, String searchPath, String glob,
                                        String outputMode, boolean caseInsensitive) throws IOException {
        int flags = caseInsensitive ? Pattern.CASE_INSENSITIVE : 0;
        Pattern regex = Pattern.compile(pattern, flags);
        PathMatcher fileMatcher = glob != null
                ? FileSystems.getDefault().getPathMatcher("glob:**/" + glob)
                : null;

        List<String> results = new ArrayList<>();
        Files.walkFileTree(Path.of(searchPath), new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                if (fileMatcher != null && !fileMatcher.matches(file)) return FileVisitResult.CONTINUE;
                try {
                    List<String> lines = Files.readAllLines(file);
                    for (int i = 0; i < lines.size(); i++) {
                        if (regex.matcher(lines.get(i)).find()) {
                            if ("content".equals(outputMode)) {
                                results.add(file + ":" + (i + 1) + ":" + lines.get(i));
                            } else {
                                results.add(file.toString());
                                break;
                            }
                        }
                    }
                } catch (IOException ignored) {}
                return FileVisitResult.CONTINUE;
            }
        });

        if (results.isEmpty()) return ToolResult.success("No matches found for: " + pattern);
        return ToolResult.success(results.stream().limit(200).collect(Collectors.joining("\n")));
    }

    @Override
    public boolean isReadOnly() { return true; }

    @Override
    public String getActivityDescription(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            return "Searching for: " + input.get("pattern").asText();
        } catch (Exception e) {
            return "Searching content";
        }
    }

    private static boolean isRgAvailable() {
        try {
            new ProcessBuilder("rg", "--version").start().waitFor();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
