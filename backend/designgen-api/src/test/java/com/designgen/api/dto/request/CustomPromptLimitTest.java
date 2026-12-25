package com.designgen.api.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.shared.validation.PromptLimits;

@DisplayName("customPrompt length limit on generation requests")
class CustomPromptLimitTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static String prompt(int length) {
        return "x".repeat(length);
    }

    @Test
    @DisplayName("DesignRequest accepts a prompt exactly at the limit and rejects one char over")
    void designRequest() {
        DesignRequest atLimit = DesignRequest.builder()
                .imagePath("img.jpg").customPrompt(prompt(PromptLimits.CUSTOM_PROMPT_MAX_LENGTH)).build();
        DesignRequest over = DesignRequest.builder()
                .imagePath("img.jpg").customPrompt(prompt(PromptLimits.CUSTOM_PROMPT_MAX_LENGTH + 1)).build();

        assertThat(validator.validate(atLimit)).isEmpty();
        assertThat(validator.validate(over)).hasSize(1)
                .first().satisfies(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("customPrompt"));
    }

    @Test
    @DisplayName("ManualGenerationRequest (free and paid manual flows) enforces the same limit")
    void manualGenerationRequest() {
        ManualGenerationRequest atLimit = ManualGenerationRequest.builder()
                .imagePath("img.jpg").customPrompt(prompt(PromptLimits.CUSTOM_PROMPT_MAX_LENGTH)).build();
        ManualGenerationRequest over = ManualGenerationRequest.builder()
                .imagePath("img.jpg").customPrompt(prompt(PromptLimits.CUSTOM_PROMPT_MAX_LENGTH + 1)).build();

        assertThat(validator.validate(atLimit)).isEmpty();
        assertThat(validator.validate(over)).hasSize(1);
    }

    @Test
    @DisplayName("a missing prompt is still valid - the field is optional")
    void nullPromptIsValid() {
        assertThat(validator.validate(DesignRequest.builder().imagePath("img.jpg").build())).isEmpty();
    }
}
