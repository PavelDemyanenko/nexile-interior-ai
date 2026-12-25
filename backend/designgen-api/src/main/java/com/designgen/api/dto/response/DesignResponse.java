package com.designgen.api.dto.response;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.TaskStatus;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignResponse {

  private String taskId;
  private String status;
  private String presetSlug;
  private String presetName;
  private String style;
  private String mood;
  private String roomType;
  private List<String> colorPalette;
  private List<String> keyElements;
  private String description;
  private String finalImagePath;
  private String originalImagePath;
  private Long processingTimeMs;
  private String error;
  private String errorCode;
  private int currentStep;
  private int totalSteps;
  private int progress;
  private LocalDateTime startedAt;
  private LocalDateTime completedAt;
  private Map<String, Object> metadata;
  private List<SuggestedProduct> suggestedProducts;
  private GenerationMode requestedMode;
  private GenerationMode effectiveMode;

  public static DesignResponse from(DesignState state) {
    if (state == null) {
      return null;
    }

    Map<String, Object> metadata = state.getMetadata();
    int progress = calculateProgress(state);
    String style = resolveFieldWithFallback(state.getStyle(), metadata, "style");
    String mood = resolveFieldWithFallback(state.getMood(), metadata, "mood");
    String roomType = resolveFieldWithFallback(state.getRoomType(), metadata, "roomType");
    List<String> colorPalette = resolveListWithFallback(state.getColorPalette(), metadata, "colorPalette");
    List<String> keyElements = resolveListWithFallback(state.getKeyElements(), metadata, "keyElements");
    String description = buildDescription(state, metadata, style, mood, roomType, colorPalette, keyElements);
    String status = resolveStatus(state, progress);
    List<SuggestedProduct> suggestedProducts = parseSuggestedProducts(state.getProducts());

    GenerationMode requestedMode = GenerationMode.fromCode((String) state.getData().get("requestedMode"));
    GenerationMode effectiveMode = GenerationMode.fromCode((String) state.getData().get("mode"));

    return DesignResponse.builder()
        .taskId(state.getTaskId())
        .status(status)
        .presetSlug(state.getPresetSlug())
        .style(style)
        .mood(mood)
        .roomType(roomType)
        .colorPalette(colorPalette != null ? colorPalette : List.of())
        .keyElements(keyElements != null ? keyElements : List.of())
        .description(description)
        .finalImagePath(state.getFinalImagePath())
        .originalImagePath(state.getImagePath())
        .processingTimeMs(state.getProcessingTimeMs())
        .error(state.getError())
        .errorCode(state.getErrorCode())
        .currentStep(state.getCurrentStep())
        .totalSteps(state.getTotalSteps())
        .progress(progress)
        .startedAt(state.getStartedAt())
        .completedAt(state.getCompletedAt())
        .metadata(metadata)
        .suggestedProducts(suggestedProducts)
        .requestedMode(requestedMode)
        .effectiveMode(effectiveMode)
        .build();
  }

  private static int calculateProgress(DesignState state) {
    int totalSteps = state.getTotalSteps();
    int currentStep = state.getCurrentStep();
    boolean isCompleted = TaskStatus.COMPLETED == state.getStatus();
    return isCompleted ? 100 : (totalSteps > 0 ? Math.min(99, (currentStep * 100) / totalSteps) : 0);
  }

  private static String resolveFieldWithFallback(String primary, Map<String, Object> metadata, String key) {
    if (primary != null) return primary;
    if (metadata != null && metadata.containsKey(key)) {
      return (String) metadata.get(key);
    }
    return null;
  }

  @SuppressWarnings("unchecked")
  private static List<String> resolveListWithFallback(List<String> primary, Map<String, Object> metadata, String key) {
    if (primary != null && !primary.isEmpty()) return primary;
    if (metadata != null) {
      return (List<String>) metadata.get(key);
    }
    return null;
  }

  private static String buildDescription(DesignState state, Map<String, Object> metadata,
      String style, String mood, String roomType,
      List<String> colorPalette, List<String> keyElements) {
    String description = state.getDescription();
    if (description == null || description.contains("не определен")) {
      description = buildDescription(style, mood, roomType, colorPalette, keyElements);
    }
    if (description == null && metadata != null) {
      description = (String) metadata.get("description");
    }
    return description;
  }

  private static String resolveStatus(DesignState state, int progress) {
    String status = state.getStatus().name();
    if (progress == 100 && TaskStatus.FAILED != state.getStatus()) {
      status = TaskStatus.COMPLETED.name();
    }
    return status;
  }

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

  @SuppressWarnings("unchecked")
  private static List<SuggestedProduct> parseSuggestedProducts(List<Object> rawProducts) {
    if (rawProducts == null || rawProducts.isEmpty()) {
      return List.of();
    }
    try {
      List<SuggestedProduct> result = new ArrayList<>();
      for (Object raw : rawProducts) {
        if (raw instanceof Map) {
          Map<String, Object> map = (Map<String, Object>) raw;
          SuggestedProduct sp = SuggestedProduct.builder()
              .productId((String) map.get("productId"))
              .name((String) map.get("name"))
              .category((String) map.get("category"))
              .style((String) map.get("style"))
              .imageUrl((String) map.get("imageUrl"))
              .purchaseUrl((String) map.get("purchaseUrl"))
              .inStock(map.get("inStock") instanceof Boolean ? (Boolean) map.get("inStock") : null)
              .visibleInImage(map.get("visibleInImage") instanceof Boolean ? (Boolean) map.get("visibleInImage") : null)
              .build();
          Object price = map.get("price");
          if (price instanceof Number) {
            sp.setPrice(new java.math.BigDecimal(price.toString()));
          }
          result.add(sp);
        }
      }
      return result;
    } catch (Exception e) {
      return List.of();
    }
  }

  private static String buildDescription(
      String style,
      String mood,
      String roomType,
      List<String> colorPalette,
      List<String> keyElements) {
    StringBuilder sb = new StringBuilder();
    sb.append("Дизайн интерьера");

    if (style != null && !style.isEmpty() && !style.equals("не определен")) {
      sb.append(" в стиле ").append(style);
    }

    if (mood != null && !mood.isEmpty() && !mood.equals("не определено")) {
      sb.append(". Настроение: ").append(mood);
    }

    if (roomType != null && !roomType.isEmpty() && !roomType.equals("не определена")) {
      sb.append(". Тип комнаты: ").append(roomType);
    }

    if (colorPalette != null && !colorPalette.isEmpty()) {
      sb.append(". Цветовая палитра: ").append(String.join(", ", colorPalette));
    }

    if (keyElements != null && !keyElements.isEmpty()) {
      sb.append(". Ключевые элементы: ").append(String.join(", ", keyElements));
    }

    return sb.toString();
  }
}
