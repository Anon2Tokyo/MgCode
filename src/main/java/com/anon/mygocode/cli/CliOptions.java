package com.anon.mygocode.cli;

import picocli.CommandLine;

/**
 * CLI options for mygo-code.
 * Maps command-line arguments to AppConfig fields.
 */
public class CliOptions {

    @CommandLine.Option(names = {"--model", "-m"},
            description = "Model to use (sonnet/opus/haiku or full name)")
    public String model;

    @CommandLine.Option(names = {"--api-key"},
            description = "API key (overrides environment variable)")
    public String apiKey;

    @CommandLine.Option(names = {"--provider"},
            description = "Provider: anthropic (default) or openai")
    public String provider;

    @CommandLine.Option(names = {"--resume", "-r"},
            description = "Resume a previous session by ID")
    public String resumeSessionId;

    @CommandLine.Option(names = {"--no-compact"},
            description = "Disable automatic context compaction")
    public boolean noCompact;

    @CommandLine.Option(names = {"--max-tokens"},
            description = "Maximum tokens per response")
    public Integer maxTokens;
}
