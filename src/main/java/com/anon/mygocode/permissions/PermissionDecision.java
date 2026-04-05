package com.anon.mygocode.permissions;

/**
 * Result of a permission check by PermissionChecker.
 */
public enum PermissionDecision {
    /** Tool execution is allowed. */
    ALLOW,

    /** Tool execution is denied. */
    DENY
}
