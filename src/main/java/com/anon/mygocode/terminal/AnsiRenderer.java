package com.anon.mygocode.terminal;

import java.io.PrintStream;

/**
 * Renders streaming LLM tokens and tool events to the terminal with ANSI colors.
 *
 * Usage pattern:
 * <pre>
 *   renderer.appendToken(token);  // called for each streamed token
 *   renderer.flush();             // called at end of response
 *   renderer.printToolCall(name, input);
 *   renderer.printToolResult(name, result, success);
 * </pre>
 */
public class AnsiRenderer {

    // ANSI escape codes
    public static final String RESET  = "\u001B[0m";
    public static final String BOLD   = "\u001B[1m";
    public static final String DIM    = "\u001B[2m";
    public static final String GREEN  = "\u001B[32m";
    public static final String YELLOW = "\u001B[33m";
    public static final String CYAN   = "\u001B[36m";
    public static final String RED    = "\u001B[31m";
    public static final String BLUE   = "\u001B[34m";

    private final PrintStream out;
    private final StringBuilder buffer = new StringBuilder();

    /**
     * Creates a renderer that writes to the given stream.
     */
    public AnsiRenderer(PrintStream out) {
        this.out = out;
    }

    /**
     * Creates a renderer that writes to stdout.
     */
    public AnsiRenderer() {
        this(System.out);
    }

    /**
     * Appends a token to the buffer and immediately prints it to the terminal.
     * Tokens are rendered in real-time as they stream from the LLM.
     */
    public void appendToken(String token) {
        if (token == null) return;
        buffer.append(token);
        out.print(token);
        out.flush();
    }

    /**
     * Flushes any buffered content and resets the buffer.
     * Call this after the streaming response completes.
     */
    public void flush() {
        if (buffer.length() > 0) {
            out.println(); // end the current line
            out.flush();
            buffer.setLength(0);
        }
    }

    /**
     * Returns the current buffer content (for testing).
     */
    public String getBuffer() {
        return buffer.toString();
    }

    /**
     * Prints a tool call notification line.
     * Example: ⚙ bash: {"command":"ls -la"}
     */
    public void printToolCall(String name, String input) {
        String truncated = truncate(input, 120);
        out.printf("%s%s⚙ %s%s: %s%s%n",
                CYAN, BOLD, name, RESET,
                DIM, truncated + RESET);
        out.flush();
    }

    /**
     * Prints a tool result line.
     * Success:  ✓ bash: <result summary>
     * Failure:  ✗ bash: <error summary>
     */
    public void printToolResult(String name, String result, boolean success) {
        String symbol = success ? "✓" : "✗";
        String color  = success ? GREEN : RED;
        String truncated = truncate(result, 200);
        out.printf("%s%s%s %s%s: %s%s%n",
                color, BOLD, symbol, name, RESET,
                DIM, truncated + RESET);
        out.flush();
    }

    /**
     * Prints an error message in red.
     */
    public void printError(String message) {
        out.printf("%s%sError: %s%s%n", RED, BOLD, RESET, message);
        out.flush();
    }

    /**
     * Prints a system/status message in dim style.
     */
    public void printSystem(String message) {
        out.printf("%s%s%s%n", DIM, message, RESET);
        out.flush();
    }

    /**
     * Prints a newline to visually separate sections.
     */
    public void println() {
        out.println();
        out.flush();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        if (s.length() <= maxLen) return s;
        return s.substring(0, maxLen) + "...";
    }
}
