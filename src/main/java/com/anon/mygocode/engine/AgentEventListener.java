package com.anon.mygocode.engine;

/**
 * Callback interface for AgentLoop events.
 * Implementations handle terminal rendering, logging, etc.
 * The loop itself has no rendering logic — it only fires events.
 */
public interface AgentEventListener {

    /** Called for each streamed token from the LLM. */
    void onToken(String token);

    /** Called when the LLM decides to invoke a tool (before permission check). */
    void onToolCall(String toolName, String inputJson);

    /** Called after permission granted, just before tool executes. */
    void onToolExecuting(String toolName, String activityDescription);

    /** Called after tool execution completes. */
    void onToolResult(String toolName, String resultSummary, boolean success);

    /** Called on non-fatal API errors (will retry or continue). */
    void onError(String message);

    /** Called when the agent loop completes normally. */
    default void onComplete() {}
}
