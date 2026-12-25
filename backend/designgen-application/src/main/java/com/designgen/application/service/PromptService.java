package com.designgen.application.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.designgen.application.agent.PromptConstants;
import com.designgen.application.graph.DesignState;
import com.designgen.application.room.RoomLayoutPromptBuilder;
import com.designgen.domain.model.DesignPreset;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class PromptService {

  private final PresetService presetService;

  public String buildReActSystemPrompt(DesignState state) {
    StringBuilder sb = new StringBuilder(PromptConstants.REACT_SYSTEM_PROMPT);

    if (state.getPresetSlug() != null && !state.getPresetSlug().isBlank()) {
      DesignPreset preset = loadPreset(state.getPresetSlug());
      String style = preset != null ? preset.getStyle() : "не указан";
      String mood = preset != null ? preset.getMood() : "не указано";
      sb.append(String.format(PromptConstants.PRESET_CONTEXT_TEMPLATE,
              state.getPresetSlug(), style, mood));
    }

    return sb.toString();
  }

  public String buildImageSystemPrompt(DesignState state) {
    StringBuilder sb = new StringBuilder(PromptConstants.IMAGE_SYSTEM_PROMPT);
    sb.append(presetImageContext(state.getPresetSlug()));
    return sb.toString();
  }

  /**
   * The same instructions the app's generation gives the image model, as one text an operator can paste into an
   * external generator for a manual task: the generation rules (incl. keeping the room's architecture), the preset's
   * parameters, and the request with the fixed layout-preservation phrases and the customer's wishes. The JSON
   * response format of {@link PromptConstants#IMAGE_SYSTEM_PROMPT} is cut off - it is for the agent pipeline, not for
   * a person or a plain image generator. No room analysis here: a manual task has none.
   */
  public String buildOperatorPrompt(String presetSlug, String customPrompt) {
    String rules = PromptConstants.IMAGE_SYSTEM_PROMPT;
    int formatSection = rules.indexOf("## Формат ответа");
    if (formatSection > 0) {
      rules = rules.substring(0, formatSection);
    }
    StringBuilder sb = new StringBuilder(rules.strip());
    sb.append("\n").append(presetImageContext(presetSlug).stripTrailing());

    sb.append("\n\n## Запрос\n");
    DesignPreset preset = presetSlug != null && !presetSlug.isBlank() ? loadPreset(presetSlug) : null;
    if (preset != null && preset.getPrompt() != null && !preset.getPrompt().isBlank()) {
      sb.append(preset.getPrompt().strip()).append(", ");
    }
    sb.append(PromptConstants.IMAGE_PRESERVE_PHRASES);
    if (customPrompt != null && !customPrompt.isBlank()) {
      sb.append("\n\nПожелания пользователя: ").append(customPrompt.strip());
    }
    return sb.toString();
  }

  /** The preset block appended to the image system prompt; empty when there is no (known) preset. */
  private String presetImageContext(String presetSlug) {
    if (presetSlug == null || presetSlug.isBlank()) {
      return "";
    }
    DesignPreset preset = loadPreset(presetSlug);
    if (preset == null) {
      log.warn("Could not load preset '{}' for image system prompt", presetSlug);
      return "";
    }
    String colorPalette = String.join(", ", preset.getColorPalette());
    return String.format(PromptConstants.PRESET_IMAGE_CONTEXT_TEMPLATE,
            presetSlug,
            preset.getStyle() != null ? preset.getStyle() : "не указан",
            preset.getMood() != null ? preset.getMood() : "не указано",
            preset.getRoomType() != null ? preset.getRoomType() : "не указан",
            preset.getPrompt() != null ? preset.getPrompt() : "не указан",
            preset.getNegativePrompt() != null ? preset.getNegativePrompt() : "нет",
            colorPalette.isEmpty() ? "не указана" : colorPalette);
  }

  /**
   * The text the image model gets on the FAST path, assembled in code (the ReAct agent's own {@code prompt} argument
   * never reaches the model on that path): the preset's positive prompt, the user's wishes, fixed layout-preservation
   * phrases and - when a room analysis exists - the measured room layout. The preset's negative prompt and palette
   * stay in the system message ({@link #buildImageSystemPrompt}).
   */
  public String buildImageUserRequest(DesignState state) {
    StringBuilder sb = new StringBuilder();
    DesignPreset preset = state.getPresetSlug() != null && !state.getPresetSlug().isBlank()
        ? loadPreset(state.getPresetSlug()) : null;
    if (preset != null && preset.getPrompt() != null && !preset.getPrompt().isBlank()) {
      sb.append(preset.getPrompt().strip()).append(", ");
    }
    sb.append(PromptConstants.IMAGE_PRESERVE_PHRASES);
    if (state.getCustomPrompt() != null && !state.getCustomPrompt().isBlank()) {
      sb.append("\n\nПожелания пользователя: ").append(state.getCustomPrompt().strip());
    }
    state.getRoomAnalysis().ifPresent(analysis -> sb.append(RoomLayoutPromptBuilder.build(analysis)));
    return sb.toString();
  }

  public String buildUserRequest(DesignState state) {
    StringBuilder sb = new StringBuilder();
    sb.append("Пожалуйста, redesign эту комнату.\n");
    sb.append("Путь к изображению: ").append(state.getImagePath()).append("\n");
    if (state.getCustomPrompt() != null && !state.getCustomPrompt().isBlank()) {
      sb.append("Пожелания пользователя: ").append(state.getCustomPrompt()).append("\n");
    }
    if (state.getPresetSlug() != null && !state.getPresetSlug().isBlank()) {
      sb.append("Пресет дизайна: ").append(state.getPresetSlug()).append("\n");
    }
    sb.append("\nПроанализируй изображение, сгенерируй новый дизайн и подбери подходящие товары.");
    return sb.toString();
  }

  private DesignPreset loadPreset(String slug) {
    Optional<DesignPreset> preset = presetService.getBySlug(slug);
    if (preset.isEmpty()) {
      log.warn("Preset not found: {}", slug);
    }
    return preset.orElse(null);
  }
}
