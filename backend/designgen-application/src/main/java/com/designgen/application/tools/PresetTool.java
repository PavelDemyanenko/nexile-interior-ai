package com.designgen.application.tools;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import com.designgen.application.service.PresetService;
import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.repository.PresetRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class PresetTool {

    private final PresetService presetService;
    private final PresetRepository presetRepository;
    private final ObjectMapper objectMapper;

    @Tool(description = """
            Загружает пресет дизайна по slug (например, 'scandinavian-minimal').
            Возвращает JSON с полным описанием пресета: стиль, настроение, тип комнаты,
            цветовая палитра, промпт, негативный промпт.
            """)
    public String getPresetBySlug(String slug) {
        log.info("Tool: getPresetBySlug slug={}", slug);
        try {
            Optional<DesignPreset> preset = presetService.getBySlug(slug);
            if (preset.isEmpty()) {
                return "Preset not found: " + slug;
            }
            return objectMapper.writeValueAsString(toPresetJson(preset.get()));
        } catch (Exception e) {
            log.error("getPresetBySlug failed", e);
            return "Error loading preset: " + e.getMessage();
        }
    }

    @Tool(description = """
            Находит пресет по запросу пользователя. Использует keyword-поиск
            по названию, описанию и стилю. Возвращает JSON-массив подходящих пресетов.
            """)
    public String findPresetByQuery(String query) {
        log.info("Tool: findPresetByQuery query={}", query);
        try {
            List<DesignPreset> presets = presetRepository.searchByKeyword(query);
            if (presets.isEmpty()) {
                return "No presets found for query: " + query;
            }
            return objectMapper.writeValueAsString(
                    presets.stream().map(this::toPresetJson).collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("findPresetByQuery failed", e);
            return "Error searching presets: " + e.getMessage();
        }
    }

    @Tool(description = "Возвращает список всех доступных активных пресетов в формате JSON-массива")
    public String getAllPresets() {
        log.info("Tool: getAllPresets");
        try {
            List<DesignPreset> presets = presetService.getAllActive();
            return objectMapper.writeValueAsString(
                    presets.stream().map(this::toPresetJson).collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("getAllPresets failed", e);
            return "Error loading presets: " + e.getMessage();
        }
    }

    @Tool(description = """
            Возвращает список пресетов по категории (стилю).
            Например: 'Скандинавский', 'Минимализм', 'Лофт'.
            """)
    public String getPresetsByCategory(String category) {
        log.info("Tool: getPresetsByCategory category={}", category);
        try {
            List<DesignPreset> presets = presetService.getByStyle(category);
            if (presets.isEmpty()) {
                return "No presets found for category: " + category;
            }
            return objectMapper.writeValueAsString(
                    presets.stream().map(this::toPresetJson).collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("getPresetsByCategory failed", e);
            return "Error loading presets by category: " + e.getMessage();
        }
    }

    private java.util.Map<String, Object> toPresetJson(DesignPreset preset) {
        java.util.Map<String, Object> json = new java.util.LinkedHashMap<>();
        json.put("slug", preset.getSlug());
        json.put("name", preset.getName());
        json.put("description", preset.getDescription());
        json.put("style", preset.getStyle());
        json.put("mood", preset.getMood());
        json.put("roomType", preset.getRoomType());
        json.put("colorPalette", preset.getColorPalette());
        json.put("prompt", preset.getPrompt());
        json.put("negativePrompt", preset.getNegativePrompt());
        // removeKeywords (sofa, chair, carpet...) are deliberately NOT exposed: they belong to the old
        // "clean the room first" step. Handed to the agent they ended up in the image prompt and the model
        // literally removed the room's sofa/rug/curtains (confirmed on scandinavian-minimal).
        json.put("premium", preset.getPremium());
        return json;
    }
}
