package com.designgen.domain.model;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.designgen.domain.converter.GenerationModeConverter;
import com.designgen.domain.converter.ResolutionConverter;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
    name = "design_task",
    schema = "designgen",
    indexes = {
      @Index(name = "idx_task_id", columnList = "taskId", unique = true),
      @Index(name = "idx_user_id", columnList = "userId"),
      @Index(name = "idx_status_started", columnList = "status, startedAt"),
      @Index(name = "idx_completed_at", columnList = "completedAt")
    })
public class DesignTask {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false, unique = true, length = 36)
  private String taskId;

  @Column(length = 36)
  private String userId;

  @Column(length = 100)
  private String presetSlug;

  @Column(columnDefinition = "TEXT")
  private String customPrompt;

  @Column(length = 500)
  private String imagePath;

  @Convert(converter = ResolutionConverter.class)
  @Column(length = 10)
  private Resolution resolution;

  @Convert(converter = GenerationModeConverter.class)
  @Column(length = 10)
  private GenerationMode mode;

  @Column(length = 500)
  private String generatedImagePath;

  @Column(length = 500)
  private String finalImagePath;

  @Column(columnDefinition = "TEXT")
  private String designPrompt;

  @Column(columnDefinition = "TEXT")
  private String negativePrompt;

  @Column(columnDefinition = "TEXT")
  private String systemPrompt;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(length = 50)
  private String style;

  @Column(length = 50)
  private String mood;

  @Column(length = 50)
  private String roomType;

  @Column(columnDefinition = "TEXT")
  private String error;

  @Column(name = "error_code", length = 20)
  private String errorCode;

  @Column(name = "color_palette", columnDefinition = "TEXT")
  private String colorPaletteJson;

  @Column(name = "key_elements", columnDefinition = "TEXT")
  private String keyElementsJson;

  @Column(name = "products", columnDefinition = "TEXT")
  private String productsJson;

  /**
   * Credits actually charged for this task, if any - currently only set for paid
   * operator-fulfilled manual generations ({@code ManualGenerationService}), where it doubles as
   * the free/paid discriminator ({@code null}/0 = free manual claim, {@code > 0} = paid) since a
   * manual task otherwise carries no such flag. Not set by the AI pipeline (FAST/RELAX) yet - see
   * {@code CreditManager}/{@code GalleryService} for how those track spend today.
   */
  @Column(name = "credits_spent")
  private Integer creditsSpent;

  @Builder.Default
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TaskStatus status = TaskStatus.PENDING;

  @Builder.Default
  @Column(nullable = false)
  private Integer currentStep = 0;

  @Builder.Default
  @Column(nullable = false)
  private Integer totalSteps = 6;

  private Long processingTimeMs;

  @Builder.Default
  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "task_step_timings",
      schema = "designgen",
      joinColumns = @JoinColumn(name = "task_id"),
      indexes = {
        @Index(name = "idx_step_timings_task_id", columnList = "task_id")
      })
  @MapKeyColumn(name = "step_name")
  @Column(name = "timestamp_ms")
  private Map<String, Long> stepTimings = new HashMap<>();

  /**
   * Eager - mutated via {@link #addMetadata} from the async generation pipeline
   * (e.g. {@code BatchAggregator.submit}), off the request thread with no
   * open-session-in-view. Lazy here throws LazyInitializationException on that
   * first {@code .put()}, which was being silently swallowed as a generic tool
   * error, leaving RELAX tasks marked COMPLETED with no image ever generated.
   */
  @Builder.Default
  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "task_metadata",
      schema = "designgen",
      joinColumns = @JoinColumn(name = "task_id"),
      indexes = {
        @Index(name = "idx_metadata_task_id", columnList = "task_id"),
        @Index(name = "idx_metadata_key_value", columnList = "key, value")
      })
  @MapKeyColumn(name = "key")
  @Column(name = "value", columnDefinition = "TEXT")
  private Map<String, String> metadata = new HashMap<>();

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private LocalDateTime startedAt;

  private LocalDateTime completedAt;

  @UpdateTimestamp
  @Column(nullable = false)
  private LocalDateTime updatedAt;

  public void startProcessing() {
    this.status = TaskStatus.PROCESSING;
    this.currentStep = 0;
  }

  public void startStep(String stepName) {
    this.currentStep++;
    this.stepTimings.put(stepName + "_start", System.currentTimeMillis());
  }

  public void endStep(String stepName) {
    this.stepTimings.put(stepName + "_end", System.currentTimeMillis());
  }

  public void complete(String finalImagePath, String description) {
    this.status = TaskStatus.COMPLETED;
    this.finalImagePath = finalImagePath;
    this.description = description;
    this.completedAt = LocalDateTime.now();
    this.processingTimeMs = java.time.Duration.between(startedAt, completedAt).toMillis();
  }

  public void fail(String error) {
    this.status = TaskStatus.FAILED;
    this.error = error;
    this.completedAt = LocalDateTime.now();
    this.processingTimeMs = java.time.Duration.between(startedAt, completedAt).toMillis();
  }

  public void addMetadata(String key, String value) {
    this.metadata.put(key, value);
  }

  public String getMetadata(String key) {
    return this.metadata.get(key);
  }

  public boolean isCompleted() {
    return status == TaskStatus.COMPLETED || status == TaskStatus.FAILED;
  }

  public boolean isSuccessful() {
    return status == TaskStatus.COMPLETED;
  }

  public int getProgress() {
    if (totalSteps == null || totalSteps == 0) return 0;
    return Math.min(100, (currentStep * 100) / totalSteps);
  }
}
