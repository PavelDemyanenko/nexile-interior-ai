package com.designgen.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Resolution enum unit tests")
class ResolutionTest {

    @Test
    @DisplayName("fromCode: valid codes return correct enum")
    void shouldReturnCorrectResolutionForValidCodes() {
        assertThat(Resolution.fromCode("1K")).isEqualTo(Resolution.RES_1K);
        assertThat(Resolution.fromCode("2K")).isEqualTo(Resolution.RES_2K);
        assertThat(Resolution.fromCode("4K")).isEqualTo(Resolution.RES_4K);
    }

    @Test
    @DisplayName("fromCode: case-insensitive")
    void shouldBeCaseInsensitive() {
        assertThat(Resolution.fromCode("1k")).isEqualTo(Resolution.RES_1K);
        assertThat(Resolution.fromCode("2k")).isEqualTo(Resolution.RES_2K);
        assertThat(Resolution.fromCode("4k")).isEqualTo(Resolution.RES_4K);
    }

    @Test
    @DisplayName("fromCode: trims whitespace")
    void shouldTrimWhitespace() {
        assertThat(Resolution.fromCode("  1K  ")).isEqualTo(Resolution.RES_1K);
    }

    @Test
    @DisplayName("fromCode: null → null")
    void shouldReturnNullForNullCode() {
        assertThat(Resolution.fromCode(null)).isNull();
    }

    @Test
    @DisplayName("fromCode: blank → null")
    void shouldReturnNullForBlankCode() {
        assertThat(Resolution.fromCode("")).isNull();
        assertThat(Resolution.fromCode("   ")).isNull();
    }

    @Test
    @DisplayName("fromCode: unknown code → IllegalArgumentException")
    void shouldThrowForUnknownCode() {
        assertThatThrownBy(() -> Resolution.fromCode("8K"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown resolution");
    }

    @Test
    @DisplayName("getCode: returns correct string representation")
    void shouldReturnCorrectCode() {
        assertThat(Resolution.RES_1K.getCode()).isEqualTo("1K");
        assertThat(Resolution.RES_2K.getCode()).isEqualTo("2K");
        assertThat(Resolution.RES_4K.getCode()).isEqualTo("4K");
    }
}
