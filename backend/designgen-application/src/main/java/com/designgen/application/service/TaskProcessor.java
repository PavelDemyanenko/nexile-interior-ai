package com.designgen.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.designgen.application.agent.DesignAgent;
import com.designgen.application.ai.RateLimitExhaustedException;
import com.designgen.application.graph.DesignState;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskProcessor {

private final DesignAgent designAgent;
    private final TaskRepository taskRepository;
    private final GalleryService galleryService;
    private final PresetService presetService;
    private final QuotaValidator quotaValidator;
    private final CreditManager creditManager;
    private final NotificationManager notificationManager;
    private final RedisProgressNotifier redisProgressNotifier;
    private final ObjectMapper objectMapper;
    private final ImageGenerationTool imageGenerationTool;
    private final PrepaidTaskSettlement prepaidSettlement;

  /** Off in the cloud (no relax queue/batch consumer): a rate-limited task fails instead of parking in RELAX forever. */
  @Value("${queue.relax.enabled:true}")
  private boolean relaxEnabled = true;

  public DesignState processTask(String taskId) {
    log.info("Processing task: {}", taskId);

    DesignTask task =
        taskRepository
            .findByTaskId(taskId)
            .orElseThrow(
                () -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));

    if (isTerminal(task.getStatus())) {
      // A queue message can be delivered again (visibility timeout, consumer restart) or arrive for a task
      // the stuck-task reaper already failed and refunded: processing it now would generate and charge
      // a second time for a result the user was told had failed.
      log.warn("Task {} is already {}, skipping (redelivered queue message)", taskId, task.getStatus());
      DesignState skipped = DesignState.initial(task.getTaskId(), task.getUserId(), task.getImagePath());
      skipped.setStatus(task.getStatus());
      return skipped;
    }

    String userId = task.getUserId();
    Resolution resolution = task.getResolution();
    GenerationMode requestedMode = task.getMode();
    GenerationMode effectiveMode = requestedMode;

    DesignState result = null;
    try {
      quotaValidator.validateResolution(userId, resolution);

      QuotaValidator.QuotaResult quotaResult =
          quotaValidator.resolveEffectiveMode(userId, requestedMode);
      effectiveMode = quotaResult.effectiveMode();
      boolean autoSwitched = quotaResult.autoSwitched();

      boolean prepaid = PrepaidTaskSettlement.isPrepaid(task);
      if (!prepaid && userId != null && !userId.isBlank()) {
        int expectedCost = imageGenerationTool.calculateExpectedCost(
            resolution, effectiveMode, task.getPresetSlug());
        if (!creditManager.hasEnoughCredits(userId, expectedCost)) {
          throw new BusinessException(
              "Insufficient credits for generation. Cost: " + expectedCost,
              ErrorCodes.INSUFFICIENT_CREDITS);
        }
      }

      if (GenerationMode.RELAX == effectiveMode) {
        task.setStatus(TaskStatus.RELAX);
      } else {
        task.setStatus(TaskStatus.PROCESSING);
      }
      taskRepository.save(task);

      if (autoSwitched) {
        notificationManager.notifyProgress(taskId, "RELAX", 5,
            "Fast limit exhausted. Switched to Relax mode. Estimated time: 10-15 minutes.");
      } else {
        notificationManager.notifyProgress(taskId, task.getStatus().name(), 0, "Задача запущена");
      }

      DesignState initialState = DesignState.initial(task.getTaskId(), task.getUserId(), task.getImagePath());
      initialState.setCustomPrompt(task.getCustomPrompt());
      initialState.setPresetSlug(task.getPresetSlug());
      initialState.getData().put("resolution", resolution != null ? resolution.getCode() : null);
      initialState.getData().put("mode", effectiveMode != null ? effectiveMode.getCode() : null);
      initialState.getData().put("requestedMode", requestedMode != null ? requestedMode.getCode() : null);
      initialState.getData().put("autoSwitched", autoSwitched);
      // Manual generation fulfilled by the AI pipeline: already settled at submission, the pipeline must not charge.
      initialState.getData().put("prepaid", prepaid);

      result = designAgent.processRequest(initialState);

      if (result.isBatchQueued()) {
        updateTask(task, result);
        task.setStatus(TaskStatus.RELAX);
        taskRepository.save(task);

        notificationManager.notifyProgress(taskId, "RELAX", 50,
            "Queued for batch processing. Image will be ready in 10-15 minutes.");
        log.info("Task {} set to RELAX, queued via aggregator", taskId);
        return result;
      }
      updateTask(task, result);

      if (result.getProducts() != null && !result.getProducts().isEmpty()) {
        redisProgressNotifier.saveProducts(taskId, result.getProducts());
      }

      int creditsSpent = result.getCreditsSpent();
      boolean wasFast = GenerationMode.RELAX != effectiveMode;
      if (creditsSpent > 0 && userId != null) {
        if (TaskStatus.FAILED == result.getStatus()) {
          creditManager.refundGeneration(userId, creditsSpent, wasFast);
        } else {
          creditManager.recordUsage(userId, creditsSpent, wasFast);
        }
      }

      if (result.getFinalImagePath() != null && TaskStatus.FAILED != result.getStatus()) {
        galleryService.saveGeneration(result, creditsSpent);
      }

      if (task.getPresetSlug() != null && !task.getPresetSlug().isBlank()) {
        try {
          presetService.incrementUsage(task.getPresetSlug());
        } catch (Exception e) {
          log.warn("Failed to increment preset usage for slug: {}", task.getPresetSlug(), e);
        }
      }

      if (TaskStatus.FAILED == result.getStatus()) {
        if (PrepaidTaskSettlement.isPrepaid(task)) {
          prepaidSettlement.settleFailure(task);
        }
        notificationManager.notifyFailure(taskId, result.getError());
      } else {
        notificationManager.notifyCompletion(taskId, result.getFinalImagePath());
      }

      return result;
    } catch (BusinessException e) {
      log.warn("Task processing rejected: {} | code={}", taskId, e.getCode());
      return handleFailure(task, result, taskId, effectiveMode, e.getMessage(), e.getCode());
    } catch (RateLimitExhaustedException e) {
      if (!relaxEnabled) {
        log.warn("Rate limit hit for task {}, Relax is disabled - failing the task", taskId, e);
        return handleFailure(task, result, taskId, effectiveMode,
            "AI provider is busy, please try again in a moment", ErrorCodes.GENERATION_FAILED);
      }
      log.warn("Rate limit hit for task {} (mode={}), auto-switching to Relax", taskId, effectiveMode, e);
      task.setStatus(TaskStatus.RELAX);
      taskRepository.save(task);

      notificationManager.notifyProgress(taskId, "RELAX", 10,
          "AI provider rate limit reached. Switched to Relax mode. "
              + "Image will be ready in 10-15 minutes via batch processing.");

      DesignState state = DesignState.initial(task.getTaskId(), task.getUserId(), task.getImagePath());
      state.setStatus(TaskStatus.RELAX);
      state.getData().put("autoSwitched", true);
      state.getData().put("rateLimited", true);
      return state;

    } catch (Exception e) {
      log.error("Task processing failed: {}", taskId, e);
      return handleFailure(task, result, taskId, effectiveMode, e.getMessage(), null);
    }
  }

  private static boolean isTerminal(TaskStatus status) {
    return status == TaskStatus.COMPLETED || status == TaskStatus.FAILED;
  }

  private DesignState handleFailure(
      DesignTask task, DesignState result, String taskId,
      GenerationMode effectiveMode, String error, String errorCode) {
    task.setStatus(TaskStatus.FAILED);
    task.setError(error);
    task.setErrorCode(errorCode);
    taskRepository.save(task);

    if (PrepaidTaskSettlement.isPrepaid(task)) {
      prepaidSettlement.settleFailure(task);
    } else {
      int spent = result != null ? result.getCreditsSpent() : 0;
      if (spent > 0 && task.getUserId() != null) {
        creditManager.refundGeneration(task.getUserId(), spent, GenerationMode.RELAX != effectiveMode);
        log.info("Refunded {} credits to user {} for failed task {}", spent, task.getUserId(), taskId);
      }
    }

    notificationManager.notifyFailure(taskId, error);

    DesignState state = DesignState.initial(task.getTaskId(), task.getUserId(), task.getImagePath());
    state.setStatus(TaskStatus.FAILED);
    state.setError(error);
    state.setErrorCode(errorCode);
    return state;
  }

  private void updateTask(DesignTask task, DesignState result) {
    task.setStatus(result.getStatus());

    task.setStyle(result.getStyle());
    task.setMood(result.getMood());
    task.setRoomType(result.getRoomType());
    task.setDescription(result.getDescription());
    task.setFinalImagePath(result.getFinalImagePath());
    task.setProcessingTimeMs(result.getProcessingTimeMs());
    task.setColorPaletteJson(toJson(result.getColorPalette()));
    task.setKeyElementsJson(toJson(result.getKeyElements()));
    if (result.getProducts() != null && !result.getProducts().isEmpty()) {
      task.setProductsJson(toJson(result.getProducts()));
    }
    // Metric: did the generated picture keep the room of the uploaded photo (room-analysis, see RoomLayoutVerifier)?
    Object layoutCheck = result.getMetadata().get("roomLayoutCheck");
    if (layoutCheck != null) {
      task.addMetadata("roomLayoutCheck", String.valueOf(layoutCheck));
    }

    if (TaskStatus.FAILED == result.getStatus()) {
      task.setError(result.getError());
      task.setErrorCode(result.getErrorCode());
    }

    taskRepository.save(task);
  }

  private String toJson(Object value) {
    if (value == null) {
      return null;
    }
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception e) {
      log.warn("Failed to serialize generation artifact to JSON", e);
      return null;
    }
  }
}
