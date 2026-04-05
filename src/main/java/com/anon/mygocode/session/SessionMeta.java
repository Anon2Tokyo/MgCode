package com.anon.mygocode.session;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Metadata for a conversation session.
 * Persisted as {session_id}.meta.json alongside the JSONL message log.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SessionMeta {

    /** UUID identifying this session. */
    private String sessionId;

    /**
     * Auto-generated title from the first user message (up to 50 chars).
     * Updated when the first user message is appended.
     */
    @Builder.Default
    private String title = "New Session";

    /** Working directory when the session was created. */
    private String cwd;

    /** Model used in this session. */
    private String model;

    /** When the session was created. */
    @Builder.Default
    private Instant createdAt = Instant.now();

    /** When the session was last modified. */
    @Builder.Default
    private Instant updatedAt = Instant.now();

    /** Number of messages in this session. */
    @Builder.Default
    private int messageCount = 0;
}
