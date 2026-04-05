package com.anon.mygocode.memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;

class MemoryServiceTest {

    @TempDir Path tempDir;

    @Test
    void loadMemoryIndex_noFile_returnsNull() throws IOException {
        MemoryService svc = new MemoryService(tempDir);
        assertThat(svc.loadMemoryIndex()).isNull();
    }

    @Test
    void updateAndLoadMemoryIndex_roundtrips() throws IOException {
        MemoryService svc = new MemoryService(tempDir);
        svc.ensureDirectories();
        svc.updateMemoryIndex("## Key facts\n- Java project");
        assertThat(svc.loadMemoryIndex()).contains("Key facts");
    }

    @Test
    void loadMemoryIndex_truncatesLargeContent() throws IOException {
        MemoryService svc = new MemoryService(tempDir);
        svc.ensureDirectories();
        String big = "x".repeat(15_000);
        svc.updateMemoryIndex(big);
        String loaded = svc.loadMemoryIndex();
        assertThat(loaded).hasSizeLessThan(11_000);
        assertThat(loaded).endsWith("... (truncated)");
    }

    @Test
    void appendToDailyLog_createsFileAndAppends() throws IOException {
        MemoryService svc = new MemoryService(tempDir);
        svc.ensureDirectories();
        svc.appendToDailyLog("Started session");
        svc.appendToDailyLog("Implemented feature X");
        String logs = svc.loadRecentLogs(1);
        assertThat(logs).contains("Started session").contains("Implemented feature X");
    }
}
