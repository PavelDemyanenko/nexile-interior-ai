package com.designgen.application.graph;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import com.designgen.application.room.RoomAnalysis;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.state.GraphStateFields;

public class DesignState extends AgentState {

  private static final com.fasterxml.jackson.databind.ObjectMapper ROOM_MAPPER =
      new com.fasterxml.jackson.databind.ObjectMapper();

  public static final Map<String, Channel<?>> SCHEMA =
      Map.of(GraphStateFields.MESSAGES, Channels.appenderWithDuplicate(List::of));

  private final Map<String, Object> data;

  public DesignState() {
    this(new HashMap<>());
  }

  public DesignState(Map<String, Object> initData) {
    super(initData != null ? new HashMap<>(initData) : new HashMap<>());
    this.data = new HashMap<>(initData != null ? initData : new HashMap<>());
    initDefaults();
  }

  private void initDefaults() {
    data.putIfAbsent(GraphStateFields.STATUS, TaskStatus.PENDING);
    data.putIfAbsent(GraphStateFields.CURRENT_STEP, 0);
    data.putIfAbsent(GraphStateFields.TOTAL_STEPS, 6);
    data.putIfAbsent(GraphStateFields.STEP_TIMINGS, new HashMap<String, Long>());
    data.putIfAbsent(GraphStateFields.METADATA, new HashMap<String, Object>());
    data.putIfAbsent(GraphStateFields.PRODUCTS, List.of());
    data.putIfAbsent(GraphStateFields.COLOR_PALETTE, List.of());
    data.putIfAbsent(GraphStateFields.KEY_ELEMENTS, List.of());
    data.putIfAbsent(GraphStateFields.REMOVE_KEYWORDS, List.of());
  }

  public Map<String, Object> getData() {
    return data;
  }

  // ===== Getters =====
  public String getTaskId() {
    return (String) data.get(GraphStateFields.TASK_ID);
  }

  public String getUserId() {
    return (String) data.get(GraphStateFields.USER_ID);
  }

  public String getPresetSlug() {
    return (String) data.get(GraphStateFields.PRESET_SLUG);
  }

  public String getCustomPrompt() {
    return (String) data.get(GraphStateFields.CUSTOM_PROMPT);
  }

  public String getImagePath() {
    return (String) data.get(GraphStateFields.IMAGE_PATH);
  }

  public String getStyle() {
    return (String) data.get(GraphStateFields.STYLE);
  }

  public String getMood() {
    return (String) data.get(GraphStateFields.MOOD);
  }

  public String getRoomType() {
    return (String) data.get(GraphStateFields.ROOM_TYPE);
  }

  @SuppressWarnings("unchecked")
  public List<String> getColorPalette() {
    Object value = data.get(GraphStateFields.COLOR_PALETTE);
    return value != null ? (List<String>) value : List.of();
  }

  @SuppressWarnings("unchecked")
  public List<String> getKeyElements() {
    Object value = data.get(GraphStateFields.KEY_ELEMENTS);
    return value != null ? (List<String>) value : List.of();
  }

  public String getDesignPrompt() {
    return (String) data.get(GraphStateFields.DESIGN_PROMPT);
  }

  public String getNegativePrompt() {
    return (String) data.get(GraphStateFields.NEGATIVE_PROMPT);
  }

  @SuppressWarnings("unchecked")
  public List<String> getRemoveKeywords() {
    Object value = data.get(GraphStateFields.REMOVE_KEYWORDS);
    return value != null ? (List<String>) value : List.of();
  }

  public String getGeneratedImagePath() {
    return (String) data.get(GraphStateFields.GENERATED_IMAGE_PATH);
  }

  public String getFinalImagePath() {
    return (String) data.get(GraphStateFields.FINAL_IMAGE_PATH);
  }

  @SuppressWarnings("unchecked")
  public List<Object> getProducts() {
    Object value = data.get(GraphStateFields.PRODUCTS);
    return value != null ? (List<Object>) value : List.of();
  }

  public String getDescription() {
    return (String) data.get(GraphStateFields.DESCRIPTION);
  }

  public Long getProcessingTimeMs() {
    return (Long) data.get(GraphStateFields.PROCESSING_TIME_MS);
  }

  @SuppressWarnings("unchecked")
  public Map<String, Long> getStepTimings() {
    Object value = data.get(GraphStateFields.STEP_TIMINGS);
    return value != null ? (Map<String, Long>) value : new HashMap<>();
  }

  public TaskStatus getStatus() {
    Object value = data.get(GraphStateFields.STATUS);
    return value != null ? (TaskStatus) value : TaskStatus.PENDING;
  }

  public String getError() {
    return (String) data.get(GraphStateFields.ERROR);
  }

  public String getErrorCode() {
    return (String) data.get(GraphStateFields.ERROR_CODE);
  }

  public int getCurrentStep() {
    Object value = data.get(GraphStateFields.CURRENT_STEP);
    return value != null ? (int) value : 0;
  }

  public int getTotalSteps() {
    Object value = data.get(GraphStateFields.TOTAL_STEPS);
    return value != null ? (int) value : 6;
  }

  public LocalDateTime getStartedAt() {
    Object value = data.get(GraphStateFields.STARTED_AT);
    if (value instanceof LocalDateTime) {
      return (LocalDateTime) value;
    }
    return null;
  }

  public LocalDateTime getCompletedAt() {
    Object value = data.get(GraphStateFields.COMPLETED_AT);
    if (value instanceof LocalDateTime) {
      return (LocalDateTime) value;
    }
    return null;
  }

  @SuppressWarnings("unchecked")
  public Map<String, Object> getMetadata() {
    Object value = data.get(GraphStateFields.METADATA);
    return value != null ? (Map<String, Object>) value : new HashMap<>();
  }

  // ===== Setters =====
  public void setTaskId(String taskId) {
    data.put(GraphStateFields.TASK_ID, taskId);
  }

  public void setUserId(String userId) {
    data.put(GraphStateFields.USER_ID, userId);
  }

  public void setPresetSlug(String presetSlug) {
    data.put(GraphStateFields.PRESET_SLUG, presetSlug);
  }

  public void setCustomPrompt(String customPrompt) {
    data.put(GraphStateFields.CUSTOM_PROMPT, customPrompt);
  }

  public void setImagePath(String imagePath) {
    data.put(GraphStateFields.IMAGE_PATH, imagePath);
  }

  public void setStyle(String style) {
    data.put(GraphStateFields.STYLE, style);
  }

  public void setMood(String mood) {
    data.put(GraphStateFields.MOOD, mood);
  }

  public void setRoomType(String roomType) {
    data.put(GraphStateFields.ROOM_TYPE, roomType);
  }

  public void setColorPalette(List<String> colorPalette) {
    data.put(
        GraphStateFields.COLOR_PALETTE,
        colorPalette != null ? List.copyOf(colorPalette) : List.of());
  }

  public void setKeyElements(List<String> keyElements) {
    data.put(
        GraphStateFields.KEY_ELEMENTS, keyElements != null ? List.copyOf(keyElements) : List.of());
  }

  public void setDesignPrompt(String designPrompt) {
    data.put(GraphStateFields.DESIGN_PROMPT, designPrompt);
  }

  public void setNegativePrompt(String negativePrompt) {
    data.put(GraphStateFields.NEGATIVE_PROMPT, negativePrompt);
  }

  /** Room analysis of the uploaded photo, kept as a JSON string so the state stays trivially serializable. */
  public java.util.Optional<RoomAnalysis> getRoomAnalysis() {
    Object value = data.get(GraphStateFields.ROOM_ANALYSIS);
    if (!(value instanceof String json) || json.isBlank()) {
      return java.util.Optional.empty();
    }
    try {
      return java.util.Optional.of(ROOM_MAPPER.readValue(json, RoomAnalysis.class));
    } catch (Exception e) {
      return java.util.Optional.empty();
    }
  }

  public void setRoomAnalysis(RoomAnalysis analysis) {
    try {
      data.put(GraphStateFields.ROOM_ANALYSIS, ROOM_MAPPER.writeValueAsString(analysis));
    } catch (Exception e) {
      data.remove(GraphStateFields.ROOM_ANALYSIS);
    }
  }

  public void setRemoveKeywords(List<String> removeKeywords) {
    data.put(
        GraphStateFields.REMOVE_KEYWORDS,
        removeKeywords != null ? List.copyOf(removeKeywords) : List.of());
  }

  public void setGeneratedImagePath(String generatedImagePath) {
    data.put(GraphStateFields.GENERATED_IMAGE_PATH, generatedImagePath);
  }

  public void setFinalImagePath(String finalImagePath) {
    data.put(GraphStateFields.FINAL_IMAGE_PATH, finalImagePath);
  }

  public void setProducts(List<Object> products) {
    data.put(GraphStateFields.PRODUCTS, products != null ? List.copyOf(products) : List.of());
  }

  public void setDescription(String description) {
    data.put(GraphStateFields.DESCRIPTION, description);
  }

  public void setProcessingTimeMs(Long processingTimeMs) {
    data.put(GraphStateFields.PROCESSING_TIME_MS, processingTimeMs);
  }

  public void setStepTimings(Map<String, Long> stepTimings) {
    data.put(
        GraphStateFields.STEP_TIMINGS,
        stepTimings != null ? new HashMap<>(stepTimings) : new HashMap<>());
  }

  public void setStatus(TaskStatus status) {
    data.put(GraphStateFields.STATUS, status);
  }

  public void setError(String error) {
    data.put(GraphStateFields.ERROR, error);
  }

  public void setErrorCode(String errorCode) {
    data.put(GraphStateFields.ERROR_CODE, errorCode);
  }

  public void setCurrentStep(int currentStep) {
    data.put(GraphStateFields.CURRENT_STEP, currentStep);
  }

  public void setTotalSteps(int totalSteps) {
    data.put(GraphStateFields.TOTAL_STEPS, totalSteps);
  }

  public void setStartedAt(LocalDateTime startedAt) {
    data.put(GraphStateFields.STARTED_AT, startedAt);
  }

  public void setCompletedAt(LocalDateTime completedAt) {
    data.put(GraphStateFields.COMPLETED_AT, completedAt);
  }

  public void setMetadata(Map<String, Object> metadata) {
    data.put(
        GraphStateFields.METADATA, metadata != null ? new HashMap<>(metadata) : new HashMap<>());
  }

  // ===== Business methods =====
  public static DesignState initial(String taskId, String userId, String imagePath) {
    DesignState state = new DesignState();
    state.setTaskId(taskId);
    state.setUserId(userId);
    state.setImagePath(imagePath);
    state.setStatus(TaskStatus.PENDING);
    state.setCurrentStep(0);
    state.setTotalSteps(6);
    state.setStartedAt(LocalDateTime.now());
    state.setStepTimings(new HashMap<>());
    state.setMetadata(new HashMap<>());
    state.setProducts(List.of());
    state.setColorPalette(List.of());
    state.setKeyElements(List.of());
    state.setRemoveKeywords(List.of());
    return state;
  }

  public void complete() {
    setStatus(TaskStatus.COMPLETED);
    setCompletedAt(LocalDateTime.now());
    LocalDateTime started = getStartedAt();
    if (started != null) {
      setProcessingTimeMs(java.time.Duration.between(started, getCompletedAt()).toMillis());
    }
  }

  public void fail(String error) {
    setStatus(TaskStatus.FAILED);
    setError(error);
    setCompletedAt(LocalDateTime.now());
  }

  public int getCreditsSpent() {
    Object value = data.get(GraphStateFields.CREDITS_SPENT);
    return value instanceof Integer ? (Integer) value : 0;
  }

  public void setCreditsSpent(int creditsSpent) {
    data.put(GraphStateFields.CREDITS_SPENT, creditsSpent);
  }

  public boolean isBatchQueued() {
    Object value = data.get(GraphStateFields.BATCH_QUEUED);
    return Boolean.TRUE.equals(value);
  }

  public void setBatchQueued(boolean batchQueued) {
    data.put(GraphStateFields.BATCH_QUEUED, batchQueued);
  }
}
