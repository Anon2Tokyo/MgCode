package com.anon.mygocode.permissions;

/**
 * Functional interface for prompting the user for a permission decision.
 * Injected into DefaultPermissionChecker for testability.
 */
@FunctionalInterface
public interface UserPrompter {

    /**
     * Prompts the user for a permission decision.
     *
     * @param toolName        the name of the tool requesting permission
     * @param toolDescription a human-readable description of the tool
     * @param inputJson       the tool's input (may be shown to the user)
     * @return "y" to allow once, "n" to deny, "a" to always allow
     */
    String prompt(String toolName, String toolDescription, String inputJson);
}
