package com.anon.mygocode;

import com.anon.mygocode.cli.CliOptions;
import picocli.CommandLine;

/**
 * mygo-code - Java AI Agent CLI
 * Java rewrite of cc-mini core modules.
 */
@CommandLine.Command(
        name = "mygocode",
        mixinStandardHelpOptions = true,
        version = "1.0-SNAPSHOT",
        description = "Interactive AI agent for software engineering tasks"
)
public class Main implements Runnable {

    @CommandLine.Mixin
    private CliOptions options;

    @Override
    public void run() {
        // Repl will be initialized here after terminal module is implemented
        System.out.println("mygo-code starting... (implementation in progress)");
    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }
}
