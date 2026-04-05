package com.anon.mygocode.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Persists conversation sessions to disk in JSONL format.
 *
 * Storage layout (compatible with cc-mini):
 * <pre>
 * {baseDir}/{sanitized_cwd}/
 *     {session_id}.jsonl       - one ChatMessage per line as JSON
 *     {session_id}.meta.json   - SessionMeta JSON
 * </pre>
 */
public class SessionStore {

    private static final ObjectMapper MAPPER = createMapper();

    private final Path sessionDir;   // {baseDir}/{sanitized_cwd}/
    private SessionMeta meta;

    private SessionStore(Path sessionDir, SessionMeta meta) {
        this.sessionDir = sessionDir;
        this.meta = meta;
    }

    // -------------------------------------------------------------------------
    // Factory methods
    // -------------------------------------------------------------------------

    /**
     * Creates a new session and persists the initial meta.json.
     *
     * @param baseDir base sessions directory (e.g. ~/.mygocode/sessions)
     * @param cwd     working directory (used to partition sessions)
     * @param model   model name
     */
    public static SessionStore create(Path baseDir, String cwd, String model) throws IOException {
        String sanitized = sanitizePath(cwd);
        Path sessionDir = baseDir.resolve(sanitized);
        Files.createDirectories(sessionDir);

        SessionMeta meta = SessionMeta.builder()
                .sessionId(UUID.randomUUID().toString())
                .cwd(cwd)
                .model(model)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .messageCount(0)
                .build();

        SessionStore store = new SessionStore(sessionDir, meta);
        store.saveMeta();
        return store;
    }

    /**
     * Loads an existing session by ID.
     *
     * @param baseDir   base sessions directory
     * @param cwd       working directory
     * @param sessionId the session UUID to load
     */
    public static SessionStore load(Path baseDir, String cwd, String sessionId) throws IOException {
        String sanitized = sanitizePath(cwd);
        Path sessionDir = baseDir.resolve(sanitized);
        Path metaFile = sessionDir.resolve(sessionId + ".meta.json");

        if (!Files.exists(metaFile)) {
            throw new IOException("Session not found: " + sessionId);
        }

        SessionMeta meta = MAPPER.readValue(metaFile.toFile(), SessionMeta.class);
        return new SessionStore(sessionDir, meta);
    }

    // -------------------------------------------------------------------------
    // Core operations
    // -------------------------------------------------------------------------

    /**
     * Appends a message to the JSONL file and updates meta.
     * If this is the first UserMessage, auto-generates the session title.
     */
    public void appendMessage(ChatMessage message) throws IOException {
        Path jsonlFile = sessionDir.resolve(meta.getSessionId() + ".jsonl");

        // Write a single JSON line
        String line = MAPPER.writeValueAsString(message);
        try (Writer w = Files.newBufferedWriter(jsonlFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            w.write(line);
            w.write(System.lineSeparator());
        }

        // Update meta
        meta.setMessageCount(meta.getMessageCount() + 1);
        meta.setUpdatedAt(Instant.now());

        // Auto-generate title from first user message
        if (meta.getTitle().equals("New Session") && message instanceof UserMessage um) {
            String text = um.singleText();
            if (text != null && !text.isBlank()) {
                String title = text.length() > 50 ? text.substring(0, 50) : text;
                meta.setTitle(title);
            }
        }

        saveMeta();
    }

    /**
     * Loads all messages from the JSONL file.
     * Returns an empty list if no messages have been saved yet.
     */
    public List<ChatMessage> loadMessages() throws IOException {
        Path jsonlFile = sessionDir.resolve(meta.getSessionId() + ".jsonl");

        if (!Files.exists(jsonlFile)) {
            return new ArrayList<>();
        }

        List<ChatMessage> messages = new ArrayList<>();
        List<String> lines = Files.readAllLines(jsonlFile, StandardCharsets.UTF_8);
        for (String line : lines) {
            if (line.isBlank()) continue;
            ChatMessage msg = MAPPER.readValue(line, ChatMessage.class);
            messages.add(msg);
        }
        return messages;
    }

    /**
     * Lists recent sessions in the same cwd partition, sorted by updatedAt descending.
     *
     * @param limit max number of sessions to return (0 = unlimited)
     */
    public List<SessionMeta> listSessions(int limit) throws IOException {
        if (!Files.exists(sessionDir)) {
            return new ArrayList<>();
        }

        List<SessionMeta> result = new ArrayList<>();
        try (Stream<Path> paths = Files.list(sessionDir)) {
            List<Path> metaFiles = paths
                    .filter(p -> p.toString().endsWith(".meta.json"))
                    .collect(Collectors.toList());

            for (Path metaFile : metaFiles) {
                try {
                    SessionMeta m = MAPPER.readValue(metaFile.toFile(), SessionMeta.class);
                    result.add(m);
                } catch (IOException e) {
                    // Skip corrupt meta files
                }
            }
        }

        result.sort(Comparator.comparing(SessionMeta::getUpdatedAt).reversed());

        if (limit > 0 && result.size() > limit) {
            return result.subList(0, limit);
        }
        return result;
    }

    /**
     * Updates the session title.
     */
    public void updateTitle(String title) throws IOException {
        meta.setTitle(title);
        meta.setUpdatedAt(Instant.now());
        saveMeta();
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    public SessionMeta getMeta() {
        return meta;
    }

    public String getSessionId() {
        return meta.getSessionId();
    }

    public Path getSessionDir() {
        return sessionDir;
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private void saveMeta() throws IOException {
        Path metaFile = sessionDir.resolve(meta.getSessionId() + ".meta.json");
        MAPPER.writeValue(metaFile.toFile(), meta);
    }

    /**
     * Sanitizes a file path for use as a directory name.
     * Replaces path separators and problematic characters with underscores.
     */
    static String sanitizePath(String path) {
        if (path == null || path.isBlank()) return "_default";
        // Replace slashes, colons, and other special characters
        return path.replaceAll("[/\\\\:*?\"<>|]", "_")
                   .replaceAll("_{2,}", "_")  // collapse multiple underscores
                   .replaceAll("^_|_$", "");  // trim leading/trailing underscores
    }

    private static ObjectMapper createMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        // Register ChatMessage serializer/deserializer
        SimpleModule module = new SimpleModule("ChatMessageModule");
        module.addSerializer(ChatMessage.class, new ChatMessageSerializer.Serializer());
        module.addDeserializer(ChatMessage.class, new ChatMessageSerializer.Deserializer());
        mapper.registerModule(module);

        return mapper;
    }
}
