package com.anon.mygocode.session;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Jackson serializer and deserializer for LangChain4j ChatMessage.
 *
 * JSONL format per line:
 * {"role":"user","content":"hello"}
 * {"role":"assistant","content":"response","tool_calls":[...]}
 * {"role":"tool","id":"123","tool_name":"bash","content":"result"}
 * {"role":"system","content":"you are..."}
 */
public class ChatMessageSerializer {

    /**
     * Serializes a ChatMessage to JSON (single line).
     */
    public static class Serializer extends JsonSerializer<ChatMessage> {

        @Override
        public void serialize(ChatMessage msg, JsonGenerator gen, SerializerProvider provider)
                throws IOException {
            gen.writeStartObject();

            ChatMessageType type = msg.type();

            switch (type) {
                case USER -> {
                    UserMessage um = (UserMessage) msg;
                    gen.writeStringField("role", "user");
                    gen.writeStringField("content", um.singleText());
                }
                case AI -> {
                    AiMessage am = (AiMessage) msg;
                    gen.writeStringField("role", "assistant");
                    if (am.text() != null) {
                        gen.writeStringField("content", am.text());
                    } else {
                        gen.writeNullField("content");
                    }
                    if (am.hasToolExecutionRequests()) {
                        gen.writeArrayFieldStart("tool_calls");
                        for (ToolExecutionRequest req : am.toolExecutionRequests()) {
                            gen.writeStartObject();
                            gen.writeStringField("id", req.id());
                            gen.writeStringField("name", req.name());
                            gen.writeStringField("arguments", req.arguments());
                            gen.writeEndObject();
                        }
                        gen.writeEndArray();
                    }
                }
                case TOOL_EXECUTION_RESULT -> {
                    ToolExecutionResultMessage trm = (ToolExecutionResultMessage) msg;
                    gen.writeStringField("role", "tool");
                    gen.writeStringField("id", trm.id());
                    gen.writeStringField("tool_name", trm.toolName());
                    gen.writeStringField("content", trm.text());
                }
                case SYSTEM -> {
                    SystemMessage sm = (SystemMessage) msg;
                    gen.writeStringField("role", "system");
                    gen.writeStringField("content", sm.text());
                }
                default -> throw new IOException("Unsupported message type: " + type);
            }

            gen.writeEndObject();
        }
    }

    /**
     * Deserializes a ChatMessage from JSON.
     */
    public static class Deserializer extends JsonDeserializer<ChatMessage> {

        @Override
        public ChatMessage deserialize(JsonParser p, DeserializationContext ctxt)
                throws IOException {
            // Parse all fields first
            String role = null;
            String content = null;
            String id = null;
            String toolName = null;
            List<ToolExecutionRequest> toolCalls = null;

            while (p.nextToken() != JsonToken.END_OBJECT) {
                String fieldName = p.currentName();
                p.nextToken(); // move to value

                switch (fieldName) {
                    case "role" -> role = p.getText();
                    case "content" -> {
                        if (p.currentToken() != JsonToken.VALUE_NULL) {
                            content = p.getText();
                        }
                    }
                    case "id" -> id = p.getText();
                    case "tool_name" -> toolName = p.getText();
                    case "tool_calls" -> {
                        toolCalls = new ArrayList<>();
                        // Array of tool call objects
                        while (p.nextToken() != JsonToken.END_ARRAY) {
                            String tcId = null;
                            String tcName = null;
                            String tcArgs = null;
                            while (p.nextToken() != JsonToken.END_OBJECT) {
                                String tcField = p.currentName();
                                p.nextToken();
                                switch (tcField) {
                                    case "id" -> tcId = p.getText();
                                    case "name" -> tcName = p.getText();
                                    case "arguments" -> tcArgs = p.getText();
                                }
                            }
                            toolCalls.add(ToolExecutionRequest.builder()
                                    .id(tcId)
                                    .name(tcName)
                                    .arguments(tcArgs)
                                    .build());
                        }
                    }
                }
            }

            if (role == null) {
                throw new IOException("Missing 'role' field in ChatMessage JSON");
            }

            return switch (role) {
                case "user" -> UserMessage.from(content != null ? content : "");
                case "assistant" -> {
                    if (toolCalls != null && !toolCalls.isEmpty()) {
                        if (content != null && !content.isBlank()) {
                            yield AiMessage.from(content, toolCalls);
                        } else {
                            yield AiMessage.from(toolCalls);
                        }
                    } else {
                        yield AiMessage.from(content != null ? content : "");
                    }
                }
                case "tool" -> ToolExecutionResultMessage.from(id, toolName, content != null ? content : "");
                case "system" -> new SystemMessage(content != null ? content : "");
                default -> throw new IOException("Unknown role: " + role);
            };
        }
    }
}
