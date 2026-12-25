package com.designgen.application.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ReAct system prompt keeps the room's layout")
class PromptConstantsTest {

    @Test
    @DisplayName("tells the agent how to compose the generateImage prompt without removing existing furniture")
    void layoutPreservationSection() {
        String prompt = PromptConstants.REACT_SYSTEM_PROMPT;
        assertThat(prompt).contains("Как составлять prompt для generateImage");
        assertThat(prompt).contains("Сохраняй планировку и ракурс");
        assertThat(prompt).contains("Никогда не проси убрать");
    }
}
