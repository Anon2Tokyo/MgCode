package com.anon.mygocode.permissions;

import com.anon.mygocode.tools.Tool;

import java.util.HashSet;
import java.util.Set;

/**
 * Default implementation of PermissionChecker.
 *
 * Permission rules:
 * 1. Read-only tools (tool.isReadOnly() == true) -> auto ALLOW
 * 2. Tools in the alwaysAllow set -> auto ALLOW
 * 3. Other write tools -> prompt user (y/n/a)
 *    y = ALLOW (this time only)
 *    n = DENY
 *    a = ALLOW + add to alwaysAllow list
 */
public class DefaultPermissionChecker implements PermissionChecker {

    private final Set<String> alwaysAllow = new HashSet<>();
    private final UserPrompter userPrompter;

    /**
     * Creates a checker with a custom prompter (e.g., for testing with a mock).
     */
    public DefaultPermissionChecker(UserPrompter userPrompter) {
        this.userPrompter = userPrompter;
    }

    /**
     * Creates a checker with the default console-based prompter.
     */
    public DefaultPermissionChecker() {
        this(DefaultPermissionChecker::consolePrompt);
    }

    /**
     * Checks whether execution of the given tool with the given input is permitted.
     *
     * @return true if ALLOW, false if DENY
     */
    @Override
    public boolean check(Tool tool, String inputJson) {
        return checkWithDecision(tool, inputJson) == PermissionDecision.ALLOW;
    }

    /**
     * Checks permission and returns the full decision enum.
     */
    public PermissionDecision checkWithDecision(Tool tool, String inputJson) {
        // Rule 1: read-only tools are always allowed
        if (tool.isReadOnly()) {
            return PermissionDecision.ALLOW;
        }

        // Rule 2: alwaysAllow list
        if (alwaysAllow.contains(tool.getName())) {
            return PermissionDecision.ALLOW;
        }

        // Rule 3: prompt user
        String response = userPrompter.prompt(tool.getName(), tool.getDescription(), inputJson);
        if (response == null) response = "n";
        response = response.trim().toLowerCase();

        switch (response) {
            case "a":
                alwaysAllow.add(tool.getName());
                return PermissionDecision.ALLOW;
            case "y":
                return PermissionDecision.ALLOW;
            default:
                return PermissionDecision.DENY;
        }
    }

    /**
     * Adds a tool name to the always-allow list.
     */
    public void addAlwaysAllow(String toolName) {
        alwaysAllow.add(toolName);
    }

    /**
     * Returns an unmodifiable view of the always-allow set (for testing).
     */
    public Set<String> getAlwaysAllow() {
        return java.util.Collections.unmodifiableSet(alwaysAllow);
    }

    /**
     * Default console prompter used in production.
     */
    private static String consolePrompt(String toolName, String toolDescription, String inputJson) {
        System.out.printf("%n[Permission] Tool: %s%n", toolName);
        System.out.printf("  Description: %s%n", toolDescription);
        if (inputJson != null && !inputJson.isBlank()) {
            String truncated = inputJson.length() > 200
                    ? inputJson.substring(0, 200) + "..."
                    : inputJson;
            System.out.printf("  Input: %s%n", truncated);
        }
        System.out.print("  Allow? [y]es / [n]o / [a]lways allow: ");
        System.out.flush();

        try {
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(System.in));
            String line = reader.readLine();
            return line != null ? line.trim() : "n";
        } catch (java.io.IOException e) {
            return "n";
        }
    }
}
