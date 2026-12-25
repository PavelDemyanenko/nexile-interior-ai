package com.designgen.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("GenerationMode enum unit tests")
class GenerationModeTest {

    @Test
    @DisplayName("fromCode: valid codes return correct enum")
    void shouldReturnCorrectModeForValidCodes() {
        assertThat(GenerationMode.fromCode("Fast")).isEqualTo(GenerationMode.FAST);
        assertThat(GenerationMode.fromCode("Relax")).isEqualTo(GenerationMode.RELAX);
    }

    @Test
    @DisplayName("fromCode: case-insensitive")
    void shouldBeCaseInsensitive() {
        assertThat(GenerationMode.fromCode("fast")).isEqualTo(GenerationMode.FAST);
        assertThat(GenerationMode.fromCode("FAST")).isEqualTo(GenerationMode.FAST);
        assertThat(GenerationMode.fromCode("relax")).isEqualTo(GenerationMode.RELAX);
        assertThat(GenerationMode.fromCode("RELAX")).isEqualTo(GenerationMode.RELAX);
    }

    @Test
    @DisplayName("fromCode: trims whitespace")
    void shouldTrimWhitespace() {
        assertThat(GenerationMode.fromCode("  Fast  ")).isEqualTo(GenerationMode.FAST);
    }

    @Test
    @DisplayName("fromCode: null → null")
    void shouldReturnNullForNullCode() {
        assertThat(GenerationMode.fromCode(null)).isNull();
    }

    @Test
    @DisplayName("fromCode: blank → null")
    void shouldReturnNullForBlankCode() {
        assertThat(GenerationMode.fromCode("")).isNull();
        assertThat(GenerationMode.fromCode("   ")).isNull();
    }

    @Test
    @DisplayName("fromCode: unknown code → IllegalArgumentException")
    void shouldThrowForUnknownCode() {
        assertThatThrownBy(() -> GenerationMode.fromCode("Turbo"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown generation mode");
    }

    @Test
    @DisplayName("getCode: returns correct string representation")
    void shouldReturnCorrectCode() {
        assertThat(GenerationMode.FAST.getCode()).isEqualTo("Fast");
        assertThat(GenerationMode.RELAX.getCode()).isEqualTo("Relax");
    }
}
