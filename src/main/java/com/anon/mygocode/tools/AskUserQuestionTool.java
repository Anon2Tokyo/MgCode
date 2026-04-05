package com.anon.mygocode.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Lets the model ask the user multiple-choice questions during a conversation.
 *
 * Presents a numbered menu for each question and reads the user's choice
 * from the terminal. Supports both single-select and multi-select modes.
 *
 * The tool is read-only: it does not modify any files or state — it only
 * captures user intent and returns it as text back to the model.
 */
public class AskUserQuestionTool implements Tool {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String getName() {
        return "AskUserQuestion";
    }

    @Override
    public String getDescription() {
        return "Ask the user one or more multiple-choice questions to clarify intent, gather " +
               "preferences, or get decisions. Each question has 2–4 labeled options plus an " +
               "automatic 'Other' option for free-form input.";
    }

    @Override
    public ToolSpecification getToolSpecification() {
        // The schema mirrors cc-mini's AskUserQuestionTool input_schema.
        // We use a free-form JsonObjectSchema since the nested array structure
        // cannot be fully expressed with the current builder DSL.
        JsonObjectSchema parameters = JsonObjectSchema.builder()
                .addStringProperty("questions_json",
                        "JSON array of question objects. Each object has: " +
                        "'question' (string), " +
                        "'options' (array of {label, description}), " +
                        "'multiSelect' (boolean, default false). " +
                        "Example: [{\"question\":\"Which style?\",\"options\":[{\"label\":\"A\",\"description\":\"Style A\"},{\"label\":\"B\",\"description\":\"Style B\"}]}]")
                .required("questions_json")
                .build();
        return ToolSpecification.builder()
                .name(getName())
                .description(getDescription())
                .parameters(parameters)
                .build();
    }

    @Override
    public ToolResult execute(String inputJson) {
        try {
            JsonNode root = MAPPER.readTree(inputJson);
            String questionsJson = root.has("questions_json")
                    ? root.get("questions_json").asText()
                    : inputJson;

            JsonNode questions = MAPPER.readTree(questionsJson);
            if (!questions.isArray() || questions.isEmpty()) {
                return ToolResult.error("'questions_json' must be a non-empty JSON array.");
            }

            List<String> answers = new ArrayList<>();
            try (Terminal terminal = TerminalBuilder.builder().system(true).build()) {
                LineReader reader = LineReaderBuilder.builder().terminal(terminal).build();
                PrintWriter out = terminal.writer();

                for (JsonNode q : questions) {
                    String answer = askQuestion(q, reader, out);
                    if (answer == null) {
                        return ToolResult.error("User cancelled.");
                    }
                    answers.add(q.path("question").asText("?") + " => " + answer);
                }
            }

            return ToolResult.success("User answered:\n" + String.join("\n", answers));

        } catch (IOException e) {
            return ToolResult.error("Failed to read user input: " + e.getMessage());
        } catch (Exception e) {
            return ToolResult.error("Invalid input: " + e.getMessage());
        }
    }

    @Override
    public boolean isReadOnly() {
        return true;
    }

    @Override
    public String getActivityDescription(String inputJson) {
        return "Asking user a question";
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Presents a single question and returns the user's answer, or null on cancel.
     */
    private String askQuestion(JsonNode q, LineReader reader, PrintWriter out) {
        String questionText = q.path("question").asText("?");
        JsonNode optionsNode = q.path("options");
        boolean multiSelect = q.path("multiSelect").asBoolean(false);

        // Build options list + always append "Other"
        List<String> labels = new ArrayList<>();
        List<String> descriptions = new ArrayList<>();
        for (JsonNode opt : optionsNode) {
            labels.add(opt.path("label").asText());
            descriptions.add(opt.path("description").asText(""));
        }
        labels.add("Other");
        descriptions.add("");

        // Print question header
        out.println();
        out.println("\u001B[1m? " + questionText + "\u001B[0m");
        for (int i = 0; i < labels.size(); i++) {
            String desc = descriptions.get(i).isBlank() ? "" : "  \u001B[90m— " + descriptions.get(i) + "\u001B[0m";
            out.printf("  %d) %s%s%n", i + 1, labels.get(i), desc);
        }

        if (multiSelect) {
            out.println("  Enter numbers separated by commas (e.g. 1,3), or type custom text:");
        } else {
            out.println("  Enter a number or type custom text:");
        }
        out.flush();

        try {
            String line = reader.readLine("> ").trim();
            if (line.isEmpty()) return null;

            if (multiSelect) {
                return parseMultiSelect(line, labels);
            } else {
                return parseSingleSelect(line, labels);
            }
        } catch (UserInterruptException e) {
            return null;
        }
    }

    private String parseSingleSelect(String input, List<String> labels) {
        try {
            int idx = Integer.parseInt(input.trim()) - 1;
            if (idx >= 0 && idx < labels.size() - 1) {  // valid non-Other option
                return labels.get(idx);
            }
        } catch (NumberFormatException ignored) {
            // fall through: treat as free-form text
        }
        return input;  // free-form text (covers "Other" + custom input)
    }

    private String parseMultiSelect(String input, List<String> labels) {
        List<String> selected = new ArrayList<>();
        for (String part : input.split(",")) {
            String s = part.trim();
            try {
                int idx = Integer.parseInt(s) - 1;
                if (idx >= 0 && idx < labels.size() - 1) {
                    selected.add(labels.get(idx));
                    continue;
                }
            } catch (NumberFormatException ignored) {
                // fall through
            }
            if (!s.isEmpty()) selected.add(s);  // free-form text
        }
        return selected.isEmpty() ? input : String.join(", ", selected);
    }
}
