package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.graph.DesignState;
import com.designgen.application.room.RoomAnalysis;
import com.designgen.domain.model.DesignPreset;

@DisplayName("Text the image model gets on the FAST path")
class PromptServiceImageRequestTest {

    private PresetService presets;
    private PromptService prompts;

    @BeforeEach
    void setUp() {
        presets = mock(PresetService.class);
        prompts = new PromptService(presets);
        DesignPreset preset = new DesignPreset();
        preset.setSlug("scandinavian-minimal");
        preset.setPrompt("scandinavian minimalism, white oak flooring, sheepskin rug");
        when(presets.getBySlug("scandinavian-minimal")).thenReturn(Optional.of(preset));
    }

    @Test
    @DisplayName("preset prompt, layout-preservation phrases, user wishes and the measured layout - in this order, no LLM involved")
    void assembledInCode() {
        DesignState state = DesignState.initial("t1", "u1", "uploads/u1/room.jpg");
        state.setPresetSlug("scandinavian-minimal");
        state.setCustomPrompt("оставить паркет");
        state.setRoomAnalysis(new RoomAnalysis("living_room", List.of(new RoomAnalysis.Window("left", "large")),
                List.of(), List.of(new RoomAnalysis.Item("sofa", "back", "large")), List.of(), List.of(), null));

        String text = prompts.buildImageUserRequest(state);

        assertThat(text).startsWith("scandinavian minimalism, white oak flooring, sheepskin rug, original room layout");
        assertThat(text).contains("existing furniture restyled but not removed or rearranged");
        assertThat(text).contains("Пожелания пользователя: оставить паркет");
        assertThat(text).contains("ROOM LAYOUT TO PRESERVE").contains("a large window on the LEFT wall");
        assertThat(text.indexOf("Пожелания")).isLessThan(text.indexOf("ROOM LAYOUT"));
        assertThat(text).doesNotContain("uploads/");
    }

    @Test
    @DisplayName("without an analysis or wishes only the preset prompt and the preservation phrases remain")
    void minimal() {
        DesignState state = DesignState.initial("t1", "u1", "uploads/u1/room.jpg");
        state.setPresetSlug("scandinavian-minimal");

        String text = prompts.buildImageUserRequest(state);

        assertThat(text).doesNotContain("ROOM LAYOUT").doesNotContain("Пожелания");
        assertThat(text).contains("sheepskin rug").contains("no structural changes");
    }

    @Test
    @DisplayName("an unknown preset does not break the request")
    void unknownPreset() {
        DesignState state = DesignState.initial("t1", "u1", "uploads/u1/room.jpg");
        state.setPresetSlug("missing");
        when(presets.getBySlug("missing")).thenReturn(Optional.empty());

        assertThat(prompts.buildImageUserRequest(state)).startsWith("original room layout and perspective");
    }
}
