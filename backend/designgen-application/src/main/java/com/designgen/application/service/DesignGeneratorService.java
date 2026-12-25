package com.designgen.application.service;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.designgen.application.graph.DesignState;
import com.designgen.application.model.NotificationMessage;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.infrastructure.queue.producer.TaskProducer;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DesignGeneratorService {

  private final TaskProcessor taskProcessor;
  private final TaskRepository taskRepository;
  private final TaskProducer taskProducer;
  private final NotificationManager notificationManager;
  private final RedisProgressNotifier redisProgressNotifier;
  private final ObjectMapper objectMapper;
  private final CreditService creditService;

  @Value("${queue.producer.enabled:false}")
  private boolean producerEnabled;

  @Value("${design.local.async:false}")
  private boolean localAsync;

  private final ExecutorService localExecutor = Executors.newCachedThreadPool();

  public DesignTask createTask(
      String userId, String imagePath, String customPrompt, String presetSlug,
      Resolution resolution, GenerationMode mode) {
    log.info("Creating task for user: {}", userId);

    DesignTask task = new DesignTask();
    task.setTaskId(UUID.randomUUID().toString());
    task.setUserId(userId);
    task.setImagePath(imagePath);
    task.setCustomPrompt(customPrompt);
    task.setPresetSlug(presetSlug);
    task.setResolution(resolution);
    task.setMode(mode);
    task.setStatus(TaskStatus.PENDING);
    return taskRepository.save(task);
  }

  public DesignState generateDesign(String userId, String imagePath, String customPrompt,
                                      String presetSlug, Resolution resolution, GenerationMode mode) {
    log.info("Generate design request: userId={}, presetSlug={}, async={}", userId, presetSlug, producerEnabled);

    DesignTask task = createTask(userId, imagePath, customPrompt, presetSlug, resolution, mode);
    return dispatch(task, userId, imagePath, resolution, mode);
  }

  /**
   * TEMPORARY (see {@link ManualAutoFulfilment}): a manual generation fulfilled by the AI pipeline. The task is marked
   * prepaid - the pipeline neither checks the balance nor charges it - and {@code creditsSpent} records what the user
   * paid at submission ({@code 0} = the free claim), so a failure can be settled ({@link PrepaidTaskSettlement}).
   */
  public DesignState submitPrepaid(String userId, String imagePath, String customPrompt, String presetSlug,
                                    Resolution resolution, int creditsPaid) {
    log.info("Prepaid manual generation: userId={}, presetSlug={}, creditsPaid={}", userId, presetSlug, creditsPaid);
    DesignTask task = createTask(userId, imagePath, customPrompt, presetSlug, resolution, GenerationMode.FAST);
    task.setCreditsSpent(creditsPaid > 0 ? creditsPaid : null);
    task.addMetadata(PrepaidTaskSettlement.PREPAID_KEY, "true");
    task = taskRepository.save(task);
    return dispatch(task, userId, imagePath, resolution, GenerationMode.FAST);
  }

  /** Admin retry: the task is already saved as PENDING (and marked prepaid) - send it to the queue / executor again. */
  public DesignState requeue(DesignTask task) {
    log.info("Requeue task {} (admin retry)", task.getTaskId());
    return dispatch(task, task.getUserId(), task.getImagePath(), task.getResolution(), task.getMode());
  }

  private DesignState dispatch(DesignTask task, String userId, String imagePath,
                                Resolution resolution, GenerationMode mode) {
    if (producerEnabled) {
      taskProducer.sendTask(TaskCreatedEvent.from(task));
      log.info("Task {} queued for async processing (mode={})", task.getTaskId(), mode);
      return pendingState(task, userId, imagePath, mode, resolution);
    }

    if (localAsync) {
      log.info("Task {} submitted to local async executor (mode={})", task.getTaskId(), mode);
      localExecutor.submit(() -> {
        try {
          taskProcessor.processTask(task.getTaskId());
        } catch (Exception e) {
          log.error("Error processing task {}", task.getTaskId(), e);
        }
      });
      return pendingState(task, userId, imagePath, mode, resolution);
    }

    return taskProcessor.processTask(task.getTaskId());
  }

  private DesignState pendingState(DesignTask task, String userId, String imagePath,
                                    GenerationMode mode, Resolution resolution) {
    DesignState pendingState = DesignState.initial(task.getTaskId(), userId, imagePath);
    pendingState.setStatus(TaskStatus.PENDING);
    pendingState.getData().put("mode", mode != null ? mode.getCode() : null);
    pendingState.getData().put("resolution", resolution != null ? resolution.getCode() : null);
    return pendingState;
  }

  public DesignState processTask(String taskId) {
    return taskProcessor.processTask(taskId);
  }

  public void boostTask(String taskId, String userId) {
    DesignTask task = taskRepository.findByTaskId(taskId)
        .orElseThrow(() -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));

    if (!task.getUserId().equals(userId)) {
      throw new BusinessException("Not task owner", ErrorCodes.AUTHORIZATION_FAILED);
    }

    if (task.getStatus() != TaskStatus.RELAX && task.getStatus() != TaskStatus.PENDING) {
      throw new BusinessException("Task is not in RELAX or PENDING state", ErrorCodes.INVALID_INPUT);
    }

    if (task.getMode() != GenerationMode.RELAX) {
      throw new BusinessException("Task is not in RELAX mode", ErrorCodes.INVALID_INPUT);
    }

    task.setMode(GenerationMode.FAST);
    task.setStatus(TaskStatus.PENDING);
    taskRepository.save(task);

    boolean spent = creditService.spend(userId, 1, null, "Boost task to FAST: " + taskId);
    if (!spent) {
      throw new BusinessException("Недостаточно кредитов для ускорения генерации", ErrorCodes.INSUFFICIENT_CREDITS);
    }

    if (producerEnabled) {
      taskProducer.sendTask(TaskCreatedEvent.from(task));
      log.info("Task {} boosted to FAST and re-queued", taskId);
    } else {
      taskProcessor.processTask(task.getTaskId());
    }
  }

  public void verifyTaskOwnership(String taskId, String userId) {
    String ownerId = taskRepository.findUserIdByTaskId(taskId)
        .orElseThrow(() -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));
    if (!ownerId.equals(userId)) {
      throw new BusinessException("Not task owner", ErrorCodes.AUTHORIZATION_FAILED);
    }
  }

  public DesignState getTaskStatus(String taskId) {
    String cached = redisProgressNotifier.getCachedStatus(taskId);
    if (cached != null) {
      try {
        NotificationMessage msg = objectMapper.readValue(cached, NotificationMessage.class);
        if (msg.status() != null) {
          TaskStatus status = TaskStatus.valueOf(msg.status());
          if (status == TaskStatus.COMPLETED || status == TaskStatus.FAILED) {
            return buildStateFromDb(taskId);
          }
          DesignState state = DesignState.initial(taskId, null, null);
          state.setStatus(status);
          if (msg.progress() != null) {
            state.getData().put("progress", msg.progress());
          }
          if (msg.message() != null) {
            state.setError(msg.message());
          }
          if (msg.finalImagePath() != null) {
            state.setFinalImagePath(msg.finalImagePath());
          }
          if (msg.error() != null) {
            state.setError(msg.error());
          }
          return state;
        }
      } catch (Exception e) {
        log.debug("Failed to parse cached status for task: {}", taskId, e);
      }
    }
    return buildStateFromDb(taskId);
  }

  private DesignState buildStateFromDb(String taskId) {
    DesignTask task =
        taskRepository
            .findByTaskId(taskId)
            .orElseThrow(
                () -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));

    DesignState state =
        DesignState.initial(task.getTaskId(), task.getUserId(), task.getImagePath());
    state.setStatus(task.getStatus());
    state.setPresetSlug(task.getPresetSlug());
    state.setStyle(task.getStyle());
    state.setMood(task.getMood());
    state.setRoomType(task.getRoomType());
    state.setDescription(task.getDescription());
    state.setFinalImagePath(task.getFinalImagePath());
    state.setProcessingTimeMs(task.getProcessingTimeMs());
    state.setError(task.getError());
    state.setErrorCode(task.getErrorCode());
    state.setColorPalette(fromJson(task.getColorPaletteJson(), new com.fasterxml.jackson.core.type.TypeReference<java.util.List<String>>() {}));
    state.setKeyElements(fromJson(task.getKeyElementsJson(), new com.fasterxml.jackson.core.type.TypeReference<java.util.List<String>>() {}));
    state.setCurrentStep(task.getCurrentStep());
    state.setTotalSteps(task.getTotalSteps());
    state.getData().put("mode", task.getMode() != null ? task.getMode().getCode() : null);
    state.getData().put("requestedMode", task.getMode() != null ? task.getMode().getCode() : null);
    state.getData().put("resolution", task.getResolution() != null ? task.getResolution().getCode() : null);
    java.util.List<Object> cachedProducts = redisProgressNotifier.getProducts(taskId);
    state.setProducts(!cachedProducts.isEmpty() ? cachedProducts
        : fromJson(task.getProductsJson(), new com.fasterxml.jackson.core.type.TypeReference<java.util.List<Object>>() {}));
    return state;
  }

  private <T> T fromJson(String json, com.fasterxml.jackson.core.type.TypeReference<T> type) {
    if (json == null || json.isBlank()) {
      return null;
    }
    try {
      return objectMapper.readValue(json, type);
    } catch (Exception e) {
      log.warn("Failed to deserialize generation artifact from JSON", e);
      return null;
    }
  }

  public void notifyBatchCompleted(String taskId, String finalImagePath, DesignTask task) {
    notificationManager.notifyBatchCompleted(taskId, finalImagePath, task);
  }

  public void notifyBatchFailed(String taskId, String error) {
    notificationManager.notifyBatchFailed(taskId, error);
  }
}
