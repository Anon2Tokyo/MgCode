package com.anon.mygocode.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolParameters;
import dev.langchain4j.agent.tool.ToolSpecification;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Executes shell commands with a configurable timeout.
 * Default timeout: 120 seconds (matches cc-mini).
 */
public class BashTool implements Tool {

    private static final int DEFAULT_TIMEOUT_SECONDS = 120;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String getName() { return "Bash"; }

    @Override
    public String getDescription() {
        return "Executes a shell command and returns stdout + stderr. " +
               "Timeout: 120 seconds. Use for running tests, git commands, builds, etc.";
    }

    @Override
    @SuppressWarnings("deprecation")
    public ToolSpecification getToolSpecification() {
        ToolParameters params = ToolParameters.builder()
                .properties(Map.of(
                    "command", Map.of("type", "string", "description", "Shell command to execute"),
                    "timeout", Map.of("type", "integer", "description", "Timeout in seconds (default: 120)"),
                    "description", Map.of("type", "string", "description", "Human-readable description of what this command does")
                ))
                .required(List.of("command"))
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
            String command = input.get("command").asText();
            int timeout = input.has("timeout") ? input.get("timeout").asInt(DEFAULT_TIMEOUT_SECONDS) : DEFAULT_TIMEOUT_SECONDS;

            return runCommand(command, timeout);
        } catch (Exception e) {
            return ToolResult.error("Bash execution failed: " + e.getMessage());
        }
    }

    private ToolResult runCommand(String command, int timeoutSeconds) throws IOException, InterruptedException {
        ProcessBuilder pb;
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            pb = new ProcessBuilder("cmd.exe", "/c", command);
        } else {
            pb = new ProcessBuilder("bash", "-c", command);
        }
        pb.redirectErrorStream(true);

        Process process = pb.start();
        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);

        if (!finished) {
            process.destroyForcibly();
            return ToolResult.error("Command timed out after " + timeoutSeconds + " seconds: " + command);
        }

        String output = new String(process.getInputStream().readAllBytes());
        int exitCode = process.exitValue();

        if (exitCode != 0) {
            return ToolResult.builder()
                    .content("Exit code " + exitCode + "\n" + output)
                    .summary("Command failed (exit " + exitCode + ")")
                    .success(false)
                    .build();
        }

        return ToolResult.success(output.isBlank() ? "(no output)" : output);
    }

    @Override
    public boolean isReadOnly() { return false; }

    @Override
    public String getActivityDescription(String inputJson) {
        try {
            JsonNode input = MAPPER.readTree(inputJson);
            if (input.has("description")) return input.get("description").asText();
            String cmd = input.get("command").asText();
            return "Running: " + (cmd.length() > 60 ? cmd.substring(0, 60) + "..." : cmd);
        } catch (Exception e) {
            return "Running command";
        }
    }
}
