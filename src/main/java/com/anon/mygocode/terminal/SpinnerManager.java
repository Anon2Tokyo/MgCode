package com.anon.mygocode.terminal;

import java.io.PrintStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Displays an animated spinner in the terminal while waiting for the LLM response.
 * Runs on a background thread. Construction starts the spinner immediately.
 *
 * Usage:
 * <pre>
 *   try (SpinnerManager spinner = new SpinnerManager("Thinking...")) {
 *       // do async work...
 *   } // spinner stops and clears line
 * </pre>
 */
public class SpinnerManager implements AutoCloseable {

    private static final String[] FRAMES = {
        "\u280B", "\u2819", "\u2839", "\u2838", "\u283C",
        "\u2834", "\u2826", "\u2827", "\u2807", "\u280F"
    };

    private static final int FRAME_DELAY_MS = 80;

    private final String message;
    private final PrintStream out;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Thread spinnerThread;

    /**
     * Creates and immediately starts the spinner with the given message.
     * Output goes to stdout.
     */
    public SpinnerManager(String message) {
        this(message, System.out);
    }

    /**
     * Creates and immediately starts the spinner.
     * Output goes to the given stream (useful for testing or redirecting output).
     */
    public SpinnerManager(String message, PrintStream out) {
        this.message = message;
        this.out = out;
        this.spinnerThread = new Thread(this::runSpinner, "spinner-thread");
        this.spinnerThread.setDaemon(true);
        this.spinnerThread.start();
    }

    /**
     * Stops the spinner and clears the spinner line from the terminal.
     */
    public void stop() {
        if (running.compareAndSet(true, false)) {
            spinnerThread.interrupt();
            try {
                spinnerThread.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            // Clear the spinner line using carriage return + spaces
            clearLine();
        }
    }

    /**
     * Alias for {@link #stop()}, supports try-with-resources.
     */
    @Override
    public void close() {
        stop();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private void runSpinner() {
        int frameIndex = 0;
        while (running.get()) {
            String frame = FRAMES[frameIndex % FRAMES.length];
            // \r returns to start of line without newline, allowing overwrite
            out.printf("\r%s%s %s%s ",
                    AnsiRenderer.CYAN, frame, message, AnsiRenderer.RESET);
            out.flush();
            frameIndex++;
            try {
                Thread.sleep(FRAME_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void clearLine() {
        // Overwrite spinner line with spaces, then return to start
        int lineLen = message.length() + 10;
        out.print("\r" + " ".repeat(lineLen) + "\r");
        out.flush();
    }
}
