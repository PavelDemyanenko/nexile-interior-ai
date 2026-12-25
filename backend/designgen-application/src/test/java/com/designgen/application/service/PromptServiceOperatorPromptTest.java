package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.domain.model.DesignPreset;

@DisplayName("Prompt an operator pastes into an external generator for a manual task")
class PromptServiceOperatorPromptTest {

    private PresetService presets;
    private PromptService prompts;

    @BeforeEach
    void setUp() {
        presets = mock(PresetService.class);
        prompts = new PromptService(presets);
        DesignPreset preset = new DesignPreset();
        preset.setSlug("scandinavian-minimal");
        preset.setStyle("Скандинавский минимализм");
        preset.setMood("Спокойный");
        preset.setPrompt("scandinavian minimalism, white oak flooring");
        preset.setNegativePrompt("clutter");
        preset.setColorPalette(List.of("#FFFFFF", "#C8B49A"));
        when(presets.getBySlug("scandinavian-minimal")).thenReturn(Optional.of(preset));
    }

    @Test
    @DisplayName("carries the app's rules that keep the room's geometry, the preset, the preservation phrases and the wishes")
    void sameRulesAsTheApp() {
        String text = prompts.buildOperatorPrompt("scandinavian-minimal", "оставить паркет");

        assertThat(text).startsWith("Ты — профессиональный генератор изображений интерьеров.");
        assertThat(text).contains("Сохраняй архитектурные особенности помещения (окна, двери, потолок)");
        assertThat(text).contains("Пресет: scandinavian-minimal").contains("Стиль: Скандинавский минимализм");
        assertThat(text).contains("Негативный промпт (избегать): clutter").contains("#FFFFFF");
        assertThat(text).contains("scandinavian minimalism, white oak flooring, original room layout and perspective");
        assertThat(text).contains("existing furniture restyled but not removed or rearranged").contains("no structural changes");
        assertThat(text).contains("Пожелания пользователя: оставить паркет");
    }

    @Test
    @DisplayName("the agent's JSON response format is not included")
    void noJsonFormat() {
        String text = prompts.buildOperatorPrompt("scandinavian-minimal", null);

        assertThat(text).doesNotContain("Формат ответа").doesNotContain("generatedImagePath").doesNotContain("\"products\"");
        assertThat(text).doesNotContain("Пожелания");
    }

    @Test
    @DisplayName("without a preset the rules and the preservation phrases remain")
    void noPreset() {
        String text = prompts.buildOperatorPrompt(null, "  ");

        assertThat(text).contains("Сохраняй архитектурные особенности помещения").doesNotContain("Параметры пресета");
        assertThat(text).contains("## Запрос").contains("original room layout and perspective").doesNotContain("Пожелания");
    }

    @Test
    @DisplayName("an unknown preset does not break the prompt")
    void unknownPreset() {
        when(presets.getBySlug("missing")).thenReturn(Optional.empty());

        assertThat(prompts.buildOperatorPrompt("missing", null))
                .contains("Сохраняй архитектурные особенности помещения")
                .contains("original room layout and perspective");
    }
}
