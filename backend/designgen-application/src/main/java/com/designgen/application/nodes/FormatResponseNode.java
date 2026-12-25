package com.designgen.application.nodes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.state.GraphStateMap;
import com.designgen.shared.exception.ErrorCodes;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class FormatResponseNode implements NodeAction<DesignState> {

  @Override
  public Map<String, Object> apply(DesignState state) {
    log.info("FormatResponseNode: executing for task: {}", state.getTaskId());

    Map<String, Object> metadata = new HashMap<>(state.getMetadata());
    metadata.put("FormatResponseNodeStatus", "started");

    try {
      // ===== БЕРЕМ ДАННЫЕ ИЗ STATE =====
      String style = state.getStyle();
      String mood = state.getMood();
      String roomType = state.getRoomType();
      List<String> colorPalette = state.getColorPalette();
      List<String> keyElements = state.getKeyElements();
      int productsCount = state.getProducts() != null ? state.getProducts().size() : 0;

      // ===== ЛОГИРУЕМ ПОЛУЧЕННЫЕ ДАННЫЕ =====
      log.info(
          "FormatResponseNode: style={}, mood={}, roomType={}, colors={}, elements={}, products={}",
          style,
          mood,
          roomType,
          colorPalette,
          keyElements,
          productsCount);

      // ===== ФОРМИРУЕМ ОПИСАНИЕ =====
      String styleStr = style != null && !style.isEmpty() ? style : "не определен";
      String moodStr = mood != null && !mood.isEmpty() ? mood : "не определено";
      String roomTypeStr = roomType != null && !roomType.isEmpty() ? roomType : "не определена";

      String colorsStr =
          (colorPalette != null && !colorPalette.isEmpty())
              ? String.join(", ", colorPalette)
              : "не указана";

      String elementsStr =
          (keyElements != null && !keyElements.isEmpty())
              ? String.join(", ", keyElements)
              : "не указаны";

      StringBuilder description = new StringBuilder();
      description.append("Дизайн интерьера");

      if (!"не определен".equals(styleStr)) {
        description.append(" в стиле ").append(styleStr);
      }

      if (!"не определено".equals(moodStr)) {
        description.append(". Настроение: ").append(moodStr);
      }

      if (!"не определена".equals(roomTypeStr)) {
        description.append(". Тип комнаты: ").append(roomTypeStr);
      }

      if (!"не указана".equals(colorsStr)) {
        description.append(". Цветовая палитра: ").append(colorsStr);
      }

      if (!"не указаны".equals(elementsStr)) {
        description.append(". Ключевые элементы: ").append(elementsStr);
      }

      description.append(". Подобрано товаров: ").append(productsCount);

      String finalDescription = description.toString();

      // ===== СОХРАНЯЕМ В STATE =====
      state.setDescription(finalDescription);

      if (state.getFinalImagePath() == null || state.getFinalImagePath().isBlank()) {
        // The ReAct agent can still finish with a valid-looking final JSON even when every
        // generateImage attempt failed (ImageGenerationTool.generateImage's failure branches
        // return a plain string instead of throwing, per its own error-recovery instructions in
        // PromptConstants) - without this check the task was silently marked COMPLETED with no
        // image, no error surfaced anywhere, and a misleading "design ready"
        // notification/email sent. TaskProcessor already knows how to handle TaskStatus.FAILED
        // correctly end-to-end (refunds spent credits, sends a failure notification instead of
        // a completion one, skips gallery persistence) - it just never received it for this
        // failure path since nothing here ever set it.
        log.warn("FormatResponseNode: no finalImagePath present for task {}, marking as FAILED",
            state.getTaskId());
        state.fail("Не удалось сгенерировать изображение дизайна. Попробуйте ещё раз.");
        state.setErrorCode(ErrorCodes.GENERATION_FAILED);
        metadata.put("FormatResponseNodeStatus", "failed_no_image");
      } else {
        state.complete();
        metadata.put("FormatResponseNodeStatus", "completed");
      }

      metadata.put("descriptionLength", finalDescription.length());

      log.info("FormatResponseNode: description={}", finalDescription);

    } catch (Exception e) {
      log.error("Error in FormatResponseNode: {}", e.getMessage());
      metadata.put("FormatResponseNodeStatus", "failed");
      metadata.put("FormatResponseNodeError", e.getMessage());
      state.setError("Formatting failed: " + e.getMessage());
    }

    // ===== ИСПРАВЛЕНО: возвращаем GraphStateMap =====
    GraphStateMap result = new GraphStateMap();
    result.metadata(metadata);
    result.put("description", state.getDescription());
    result.put("status", state.getStatus());
    result.put("error", state.getError());
    result.put("errorCode", state.getErrorCode());
    result.put("processingTimeMs", state.getProcessingTimeMs());
    result.put("finalImagePath", state.getFinalImagePath());
    return result;
  }
}
