package com.designgen.application.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.designgen.application.service.PresetService;
import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.repository.PresetRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("PresetTool output for the ReAct agent")
class PresetToolTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("removeKeywords are not exposed - the agent copied them into the image prompt and the room's furniture vanished")
    void removeKeywordsAreNotExposed() throws Exception {
        DesignPreset preset = new DesignPreset();
        preset.setSlug("scandinavian-minimal");
        preset.setPrompt("scandinavian minimalism, white oak flooring");
        preset.setNegativePrompt("clutter");
        preset.setRemoveKeywords(List.of("sofa", "chair", "carpet", "curtain", "rug"));
        PresetService service = mock(PresetService.class);
        when(service.getBySlug("scandinavian-minimal")).thenReturn(Optional.of(preset));
        PresetTool tool = new PresetTool(service, mock(PresetRepository.class), mapper);

        String json = tool.getPresetBySlug("scandinavian-minimal");
        JsonNode node = mapper.readTree(json);

        assertThat(node.has("removeKeywords")).isFalse();
        assertThat(json).doesNotContain("sofa").doesNotContain("carpet");
        assertThat(node.path("prompt").asText()).contains("white oak flooring");
        assertThat(node.path("negativePrompt").asText()).isEqualTo("clutter");
    }
}
