package com.designgen.application.nodes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ReActNode.extractJsonObject: tolerant parsing of the final answer")
class ReActNodeJsonExtractionTest {

    @Test
    @DisplayName("plain JSON is returned unchanged")
    void plain() {
        assertThat(ReActNode.extractJsonObject("{\"style\":\"loft\"}")).isEqualTo("{\"style\":\"loft\"}");
    }

    @Test
    @DisplayName("a ```json fence is stripped")
    void fenced() {
        assertThat(ReActNode.extractJsonObject("```json\n{\"style\":\"loft\",\"mood\":\"calm\"}\n```"))
                .isEqualTo("{\"style\":\"loft\",\"mood\":\"calm\"}");
    }

    @Test
    @DisplayName("prose before and after the object is dropped, nested braces are kept")
    void prose() {
        assertThat(ReActNode.extractJsonObject("Here is the summary: {\"a\":{\"b\":1},\"c\":[1,2]} Hope it helps."))
                .isEqualTo("{\"a\":{\"b\":1},\"c\":[1,2]}");
    }

    @Test
    @DisplayName("text without an object and null are returned as they are")
    void noObject() {
        assertThat(ReActNode.extractJsonObject("no json here")).isEqualTo("no json here");
        assertThat(ReActNode.extractJsonObject(null)).isNull();
    }
}
