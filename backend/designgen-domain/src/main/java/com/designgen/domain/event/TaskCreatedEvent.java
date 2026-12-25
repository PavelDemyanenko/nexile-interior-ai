package com.designgen.domain.event;

import java.time.LocalDateTime;

import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;

import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder
public class TaskCreatedEvent {

  private final String taskId;
  private final String userId;
  private final String presetSlug;
  private final String customPrompt;
  private final String imagePath;
  private final Resolution resolution;
  private final GenerationMode mode;
  private final LocalDateTime createdAt;
  private final String source;

  public static TaskCreatedEvent from(com.designgen.domain.model.DesignTask task) {
    return TaskCreatedEvent.builder()
        .taskId(task.getTaskId())
        .userId(task.getUserId())
        .presetSlug(task.getPresetSlug())
        .customPrompt(task.getCustomPrompt())
        .imagePath(task.getImagePath())
        .resolution(task.getResolution())
        .mode(task.getMode())
        .createdAt(task.getStartedAt())
        .source("SYSTEM")
        .build();
  }

  @Override
  public String toString() {
    return String.format(
        "TaskCreatedEvent{taskId='%s', userId='%s', presetSlug='%s'}", taskId, userId, presetSlug);
  }
}
