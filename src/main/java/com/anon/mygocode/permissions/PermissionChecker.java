package com.anon.mygocode.permissions;

import com.anon.mygocode.tools.Tool;

/**
 * Checks whether a tool execution is permitted.
 * Read-only tools are auto-approved.
 * Non-read-only tools may require user confirmation.
 *
 * Full implementation is in F07; this interface is defined here
 * so AgentLoop (F03) can compile without a circular dependency.
 */
public interface PermissionChecker {

    /**
     * Checks whether execution of the given tool with the given input is permitted.
     *
     * @param tool      the tool to check
     * @param inputJson the tool's input as JSON
     * @return true if execution is allowed, false if denied
     */
    boolean check(Tool tool, String inputJson);
}
