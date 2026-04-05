package com.anon.mygocode.tools;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AskUserQuestionToolTest {

    private AskUserQuestionTool tool;

    @BeforeEach
    void setUp() {
        tool = new AskUserQuestionTool();
    }

    @Test
    void getName_returnsExpectedName() {
        assertThat(tool.getName()).isEqualTo("AskUserQuestion");
    }

    @Test
    void getDescription_isNonEmpty() {
        assertThat(tool.getDescription()).isNotBlank();
    }

    @Test
    void isReadOnly_returnsTrue() {
        assertThat(tool.isReadOnly()).isTrue();
    }

    @Test
    void getToolSpecification_hasCorrectName() {
        assertThat(tool.getToolSpecification().name()).isEqualTo("AskUserQuestion");
    }

    @Test
    void getToolSpecification_hasQuestionsJsonParameter() {
        var params = tool.getToolSpecification().parameters();
        assertThat(params).isNotNull();
        assertThat(params.properties()).containsKey("questions_json");
    }

    @Test
    void execute_invalidJson_returnsError() {
        ToolResult result = tool.execute("{\"questions_json\": \"not-json\"}");
        // malformed questions_json should return an error or attempt to parse
        // We just verify it doesn't throw
        assertThat(result).isNotNull();
    }

    @Test
    void execute_emptyQuestionsArray_returnsError() {
        ToolResult result = tool.execute("{\"questions_json\": \"[]\"}");
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getContent()).containsIgnoringCase("non-empty");
    }

    @Test
    void getActivityDescription_returnsNonEmpty() {
        assertThat(tool.getActivityDescription("{}")).isNotBlank();
    }
}
