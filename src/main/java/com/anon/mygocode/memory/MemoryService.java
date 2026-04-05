package com.anon.mygocode.memory;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * KAIROS cross-session memory service.
 *
 * File structure:
 *   {memoryDir}/MEMORY.md          — index (max 10k chars, loaded into system prompt)
 *   {memoryDir}/logs/YYYY/MM/DD.md — daily logs
 *
 * New capability: attaches outside the AgentLoop via SystemPromptBuilder.withMemory().
 */
public class MemoryService {

    private static final int MAX_MEMORY_INDEX_CHARS = 10_000;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final Path memoryDir;

    public MemoryService(Path memoryDir) {
        this.memoryDir = memoryDir;
    }

    public void ensureDirectories() throws IOException {
        Files.createDirectories(memoryDir);
        Files.createDirectories(dailyLogDir());
    }

    /**
     * Loads MEMORY.md content (truncated to MAX_MEMORY_INDEX_CHARS).
     * Returns null if the file does not exist yet.
     */
    public String loadMemoryIndex() throws IOException {
        Path indexFile = memoryDir.resolve("MEMORY.md");
        if (!Files.exists(indexFile)) return null;
        String content = Files.readString(indexFile);
        if (content.length() > MAX_MEMORY_INDEX_CHARS) {
            content = content.substring(0, MAX_MEMORY_INDEX_CHARS) + "\n... (truncated)";
        }
        return content;
    }

    /**
     * Appends a timestamped entry to today's daily log.
     */
    public void appendToDailyLog(String entry) throws IOException {
        Path logFile = dailyLogFile();
        Files.createDirectories(logFile.getParent());

        String timestamp = LocalDateTime.now().format(TIME_FMT);
        String line = "- [" + timestamp + "] " + entry + "\n";

        if (!Files.exists(logFile)) {
            Files.writeString(logFile,
                    "# " + LocalDate.now().format(DATE_FMT) + "\n\n" + line);
        } else {
            Files.writeString(logFile, line, StandardOpenOption.APPEND);
        }
    }

    /**
     * Updates MEMORY.md with new content (replaces existing).
     */
    public void updateMemoryIndex(String content) throws IOException {
        Files.writeString(memoryDir.resolve("MEMORY.md"), content);
    }

    /**
     * Reads recent daily logs (last N days that exist).
     */
    public String loadRecentLogs(int days) throws IOException {
        StringBuilder sb = new StringBuilder();
        LocalDate today = LocalDate.now();
        for (int i = 0; i < days; i++) {
            Path logFile = dailyLogFile(today.minusDays(i));
            if (Files.exists(logFile)) {
                sb.append(Files.readString(logFile)).append("\n");
            }
        }
        return sb.toString();
    }

    public Path getMemoryDir() { return memoryDir; }

    // -------------------------------------------------------------------------

    private Path dailyLogDir() {
        LocalDate today = LocalDate.now();
        return memoryDir.resolve("logs")
                .resolve(String.valueOf(today.getYear()))
                .resolve(String.format("%02d", today.getMonthValue()));
    }

    private Path dailyLogFile() {
        return dailyLogDir().resolve(LocalDate.now().format(DATE_FMT) + ".md");
    }

    private Path dailyLogFile(LocalDate date) {
        return memoryDir.resolve("logs")
                .resolve(String.valueOf(date.getYear()))
                .resolve(String.format("%02d", date.getMonthValue()))
                .resolve(date.format(DATE_FMT) + ".md");
    }
}
