package com.designgen.application.service;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.storage.StorageService;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Read-only admin view of every generation of every user (the "all generations" page): who generated what, how it was
 * produced, its status and result. Counterpart of the operator queue ({@link ManualGenerationService}), which only shows
 * tasks that wait for an operator.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminGenerationService {

  private static final long PRESIGNED_URL_TTL_SECONDS = 3600;
  private static final int MAX_PAGE_SIZE = 100;

  private final TaskRepository taskRepository;
  private final UserRepository userRepository;
  private final PresetRepository presetRepository;
  private final StorageService storageService;
  private final ObjectMapper objectMapper;
  private final CreditService creditService;
  private final DesignGeneratorService designGeneratorService;
  private final ThumbnailService thumbnailService;

  /** How a generation was produced - what an admin wants to tell apart at a glance. */
  public enum Kind {
    /** Regular AI generation, FAST mode. */
    FAST,
    /** Regular AI generation, RELAX (batch) mode. */
    RELAX,
    /** The one free claim (0 CR). */
    FREE_MANUAL,
    /** The paid "Economy" manual generation. */
    ECONOMY_MANUAL
  }

  public record GenerationView(
      String taskId,
      String userId,
      String userEmail,
      LocalDateTime createdAt,
      LocalDateTime completedAt,
      String status,
      Kind kind,
      /** True when a manual generation was fulfilled by the AI pipeline instead of an operator. */
      boolean autoFulfilled,
      String resolution,
      String presetSlug,
      String presetName,
      String customPrompt,
      Integer creditsSpent,
      Long processingTimeMs,
      String error,
      String errorCode,
      String inputImageUrl,
      String resultImageUrl,
      /** Small preview of the input photo for the list card; {@code null} falls back to {@code inputImageUrl}. */
      String inputThumbUrl,
      /** Small preview of the result for the list card; the full {@code resultImageUrl} is used for the lightbox. */
      String resultThumbUrl,
      Integer productsCount) {
  }

  /** Task counts per status since {@code since}. */
  public record Summary(LocalDateTime since, Map<String, Long> byStatus, long total) {
  }

  @Transactional(readOnly = true)
  public Page<GenerationView> list(TaskStatus status, String emailQuery, int page, int size) {
    Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE),
        Sort.by(Sort.Direction.DESC, "startedAt"));

    Page<DesignTask> tasks;
    String q = emailQuery == null ? "" : emailQuery.trim();
    if (!q.isEmpty()) {
      List<String> userIds = userRepository.findUserIdsByEmailContaining(q);
      if (userIds.isEmpty()) {
        return Page.empty(pageable);
      }
      tasks = status != null
          ? taskRepository.findByStatusAndUserIdIn(status, userIds, pageable)
          : taskRepository.findByUserIdIn(userIds, pageable);
    } else {
      tasks = status != null ? taskRepository.findByStatus(status, pageable) : taskRepository.findAll(pageable);
    }

    Map<String, User> users = userRepository
        .findByUserIdIn(tasks.getContent().stream().map(DesignTask::getUserId).filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet()))
        .stream().collect(Collectors.toMap(User::getUserId, u -> u, (a, b) -> a));
    Map<String, String> presetNames = new HashMap<>();
    return tasks.map(t -> toView(t, users.get(t.getUserId()), presetNames));
  }

  @Transactional(readOnly = true)
  public Summary summary(int days) {
    LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, days));
    Map<TaskStatus, Long> counts = new EnumMap<>(TaskStatus.class);
    for (Object[] row : taskRepository.countByStatusSince(since)) {
      counts.put((TaskStatus) row[0], ((Number) row[1]).longValue());
    }
    Map<String, Long> byStatus = new java.util.LinkedHashMap<>();
    counts.forEach((k, v) -> byStatus.put(k.name(), v));
    return new Summary(since, byStatus, counts.values().stream().mapToLong(Long::longValue).sum());
  }

  /**
   * Admin action: (re)run a manual generation that never produced a result with the AI pipeline - a task that failed
   * (provider error, ...) or still waits for an operator nobody has. The task becomes a prepaid one (the pipeline
   * charges nothing), the user keeps what they were shown: a free claim stays consumed (re-consumed if the failure had
   * restored it), a paid price is spent again if the failure had refunded it. On completion the user gets the usual
   * "design ready" email and notification.
   *
   * <p>Not {@code @Transactional}: the PENDING status must be committed before the queue consumer picks the task up.
   */
  public String retryWithAi(String taskId) {
    DesignTask task = taskRepository.findByTaskId(taskId)
        .orElseThrow(() -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));
    if (task.getStatus() != TaskStatus.FAILED && task.getStatus() != TaskStatus.AWAITING_OPERATOR) {
      throw new BusinessException(
          "Only a failed task or one waiting for an operator can be retried (now " + task.getStatus() + ")",
          ErrorCodes.INVALID_INPUT);
    }
    if (task.getFinalImagePath() != null || task.getUserId() == null) {
      throw new BusinessException("The task already has a result or no owner", ErrorCodes.INVALID_INPUT);
    }

    boolean wasFailed = task.getStatus() == TaskStatus.FAILED;
    boolean prepaid = PrepaidTaskSettlement.isPrepaid(task);
    boolean paid = task.getCreditsSpent() != null && task.getCreditsSpent() > 0;
    if (wasFailed && !prepaid && !paid && task.getMode() != null) {
      // a regular AI generation that failed was refunded/never charged and is not a "manual" promise: nothing to retry
      throw new BusinessException("Only manual generations can be retried here", ErrorCodes.INVALID_INPUT);
    }

    if (wasFailed && prepaid) {
      // the failure settled the task (refund / restored free right): take it back, the user is getting the result now
      if (paid) {
        if (!creditService.spend(task.getUserId(), task.getCreditsSpent(), task.getTaskId(),
            "Manual generation retried: " + task.getTaskId())) {
          throw new BusinessException("Insufficient credits to retry the paid task", ErrorCodes.INSUFFICIENT_CREDITS);
        }
      } else {
        userRepository.claimFreeManualGeneration(task.getUserId());
      }
    }

    task.setStatus(TaskStatus.PENDING);
    task.setError(null);
    task.setErrorCode(null);
    task.setCompletedAt(null);
    task.setMode(GenerationMode.FAST);
    task.addMetadata(PrepaidTaskSettlement.PREPAID_KEY, "true");
    taskRepository.save(task);

    designGeneratorService.requeue(task);
    log.info("Admin retry: task {} re-run by the AI pipeline (wasFailed={}, paid={})", taskId, wasFailed, paid);
    return task.getTaskId();
  }

  /** Package-private for tests. */
  static Kind kindOf(DesignTask task) {
    boolean paid = task.getCreditsSpent() != null && task.getCreditsSpent() > 0;
    boolean manualOrigin = isPrepaid(task)
        || task.getStatus() == TaskStatus.AWAITING_OPERATOR
        || (task.getMode() == null && paid);
    if (manualOrigin) {
      return paid ? Kind.ECONOMY_MANUAL : Kind.FREE_MANUAL;
    }
    if (task.getMode() == GenerationMode.RELAX) {
      return Kind.RELAX;
    }
    // A free manual task finished by an operator has no mode and no credits: it is not a regular FAST one.
    return task.getMode() == null && task.getFinalImagePath() != null
        && task.getFinalImagePath().startsWith("manual-results/") ? Kind.FREE_MANUAL : Kind.FAST;
  }

  private static boolean isPrepaid(DesignTask task) {
    return PrepaidTaskSettlement.isPrepaid(task);
  }

  private GenerationView toView(DesignTask t, User user, Map<String, String> presetNames) {
    String result = t.getFinalImagePath() != null ? t.getFinalImagePath() : t.getGeneratedImagePath();
    return new GenerationView(
        t.getTaskId(),
        t.getUserId(),
        user != null ? user.getEmail() : null,
        t.getStartedAt(),
        t.getCompletedAt(),
        t.getStatus() != null ? t.getStatus().name() : null,
        kindOf(t),
        isPrepaid(t),
        t.getResolution() != null ? t.getResolution().getCode() : null,
        t.getPresetSlug(),
        presetName(t.getPresetSlug(), presetNames),
        t.getCustomPrompt(),
        t.getCreditsSpent(),
        t.getProcessingTimeMs(),
        t.getError(),
        t.getErrorCode(),
        url(t.getImagePath()),
        url(result),
        thumbUrl(t.getImagePath()),
        thumbUrl(result),
        productsCount(t.getProductsJson()));
  }

  private String presetName(String slug, Map<String, String> cache) {
    if (slug == null || slug.isBlank()) {
      return null;
    }
    return cache.computeIfAbsent(slug,
        s -> presetRepository.findBySlug(s).map(DesignPreset::getName).orElse(s));
  }

  private String url(String path) {
    if (path == null || path.isBlank()) {
      return null;
    }
    try {
      return storageService.getUrl(path, PRESIGNED_URL_TTL_SECONDS);
    } catch (Exception e) {
      log.warn("Could not build a URL for {}: {}", path, e.getMessage());
      return null;
    }
  }

  /** Presigned small-preview URL for a card; falls back to the full image when no thumbnail can be built. */
  private String thumbUrl(String path) {
    String key = thumbnailService.ensureThumb(path);
    return url(key != null ? key : path);
  }

  private Integer productsCount(String productsJson) {
    if (productsJson == null || productsJson.isBlank()) {
      return null;
    }
    try {
      JsonNode node = objectMapper.readTree(productsJson);
      return node.isArray() ? node.size() : null;
    } catch (Exception e) {
      return null;
    }
  }
}
