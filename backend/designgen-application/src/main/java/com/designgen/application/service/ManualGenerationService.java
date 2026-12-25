package com.designgen.application.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.Product;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.ProductRepository;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.billing.service.CreditService;
import com.designgen.infrastructure.storage.StorageService;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Design generations fulfilled by a human operator instead of the AI pipeline - either the
 * one-time free (0 CR) claim per account ({@link #claimFreeGeneration}), or the uncapped paid
 * variant ({@link #claimPaidManualGeneration}, positioned as RELAX's replacement while Google
 * Batch API can't be billed from this account - see {@code AiGateway}/{@code BatchAggregator}).
 * Tasks created here never reach {@link TaskProducer}/{@link TaskProcessor}/the ReAct agent - the
 * only way out of {@link TaskStatus#AWAITING_OPERATOR} is {@link #completeManualTask} or
 * {@link #rejectManualTask}, both below, mirroring {@link BatchCompletionService}'s completion
 * sequence. {@code DesignTask.creditsSpent} doubles as the free/paid discriminator (null/0 = free,
 * &gt;0 = paid) since a manual task otherwise carries no such flag.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ManualGenerationService {

  private static final long PRESIGNED_URL_TTL_SECONDS = 3600;

  private final UserRepository userRepository;
  private final TaskRepository taskRepository;
  private final PresetRepository presetRepository;
  private final ProductRepository productRepository;
  private final StorageService storageService;
  private final NotificationManager notificationManager;
  private final DesignGeneratorService designGeneratorService;
  private final ImageGenerationTool imageGenerationTool;
  private final CreditService creditService;
  private final QuotaValidator quotaValidator;
  private final ObjectMapper objectMapper;
  private final FreeGenerationLimiter freeGenerationLimiter;
  private final ManualTaskOperatorNotifier operatorNotifier;
  private final PromptService promptService;

  @Transactional(readOnly = true)
  public boolean isEligible(String userId) {
    return userRepository.findByUserId(userId)
        .map(u -> u.getFreeManualGenerationClaimedAt() == null)
        .orElse(false);
  }

  public String claimFreeGeneration(String userId, String imagePath, String presetSlug, String customPrompt) {
    return claimFreeGeneration(userId, imagePath, presetSlug, customPrompt, null);
  }

  /** @param deviceId the app's stable install id ({@code X-Device-Id}), or {@code null} if the client sent none. */
  @Transactional
  public String claimFreeGeneration(
      String userId, String imagePath, String presetSlug, String customPrompt, String deviceId) {
    if (!userRepository.existsByUserId(userId)) {
      throw new BusinessException(
          "A registered account is required for the free manual generation", ErrorCodes.ACCOUNT_REQUIRED);
    }

    int claimed = userRepository.claimFreeManualGeneration(userId);
    if (claimed == 0) {
      throw new BusinessException(
          "Free manual generation already used", ErrorCodes.MANUAL_GENERATION_ALREADY_USED);
    }
    // After the per-account claim: a limit hit here rolls the claim back (BusinessException), so the
    // user keeps the right and can retry tomorrow.
    freeGenerationLimiter.acquire(userId, deviceId);

    DesignTask task = DesignTask.builder()
        .taskId(UUID.randomUUID().toString())
        .userId(userId)
        .imagePath(imagePath)
        .presetSlug(presetSlug)
        .customPrompt(customPrompt)
        .resolution(Resolution.RES_1K)
        // mode deliberately left null - not RELAX, so boostTask's mode check
        // (on top of its status check) can never treat this as boostable.
        .status(TaskStatus.AWAITING_OPERATOR)
        .build();
    task = taskRepository.save(task);

    notificationManager.notifyProgress(
        task.getTaskId(), TaskStatus.AWAITING_OPERATOR.name(), 0,
        "Ваш дизайн уже в работе, скоро будет готов");

    operatorNotifier.taskAwaitingOperator(task, false);

    log.info("Free manual generation claimed: userId={}, taskId={}", userId, task.getTaskId());
    return task.getTaskId();
  }

  /**
   * Paid, uncapped counterpart to {@link #claimFreeGeneration} - RELAX's replacement while Google
   * Batch API can't be billed from this account. Charges the same price RELAX would have
   * ({@link ImageGenerationTool#calculateManualGenerationCost}) upfront, since there's no async
   * pipeline step here that could fail the way AI generation can (the only way this doesn't
   * complete is an operator rejection, which {@link #rejectManualTask} refunds).
   */
  @Transactional
  public String claimPaidManualGeneration(
      String userId, String imagePath, String presetSlug, String customPrompt, Resolution resolution) {
    // Same plan/role gate as the AI pipeline (TaskProcessor) - without it, 4K was reachable on
    // any plan through this path alone.
    quotaValidator.validateResolution(userId, resolution);

    boolean premium = presetSlug != null
        && presetRepository.findBySlug(presetSlug).map(DesignPreset::getPremium).orElse(false);
    int cost = imageGenerationTool.calculateManualGenerationCost(resolution, premium);

    if (!creditService.hasEnoughCredits(userId, cost)) {
      throw new BusinessException(
          "Insufficient credits for manual generation. Cost: " + cost, ErrorCodes.INSUFFICIENT_CREDITS);
    }

    String taskId = UUID.randomUUID().toString();
    if (!creditService.spend(userId, cost, taskId, "Manual paid generation: " + taskId)) {
      // Rare race with hasEnoughCredits above - throwing here rolls back this whole
      // @Transactional method, so no DesignTask row is ever persisted for it.
      throw new BusinessException(
          "Insufficient credits for manual generation. Cost: " + cost, ErrorCodes.INSUFFICIENT_CREDITS);
    }

    DesignTask task = DesignTask.builder()
        .taskId(taskId)
        .userId(userId)
        .imagePath(imagePath)
        .presetSlug(presetSlug)
        .customPrompt(customPrompt)
        .resolution(resolution)
        // mode deliberately left null - same reasoning as claimFreeGeneration.
        .status(TaskStatus.AWAITING_OPERATOR)
        .creditsSpent(cost)
        .build();
    task = taskRepository.save(task);

    notificationManager.notifyProgress(
        task.getTaskId(), TaskStatus.AWAITING_OPERATOR.name(), 0,
        "Ваш дизайн уже в работе, скоро будет готов");

    operatorNotifier.taskAwaitingOperator(task, true);

    log.info("Paid manual generation claimed: userId={}, taskId={}, cost={}", userId, task.getTaskId(), cost);
    return task.getTaskId();
  }

  @Transactional(readOnly = true)
  public Page<ManualTaskSummary> listPendingTasks(Pageable pageable) {
    return taskRepository.findByStatusOrderByStartedAtAsc(TaskStatus.AWAITING_OPERATOR, pageable)
        .map(this::toSummary);
  }

  @Transactional(readOnly = true)
  public ManualTaskSummary getPendingTask(String taskId) {
    DesignTask task = taskRepository.findByTaskId(taskId)
        .orElseThrow(() -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));
    if (task.getStatus() != TaskStatus.AWAITING_OPERATOR) {
      throw new BusinessException(
          "Task is not awaiting an operator", ErrorCodes.MANUAL_TASK_ALREADY_RESOLVED);
    }
    return toSummary(task);
  }

  private ManualTaskSummary toSummary(DesignTask task) {
    String imageUrl = task.getImagePath() != null
        ? storageService.getUrl(task.getImagePath(), PRESIGNED_URL_TTL_SECONDS) : null;

    DesignPreset preset = task.getPresetSlug() != null
        ? presetRepository.findBySlug(task.getPresetSlug()).orElse(null) : null;

    return new ManualTaskSummary(
        task.getTaskId(),
        task.getUserId(),
        task.getStartedAt(),
        imageUrl,
        task.getCustomPrompt(),
        task.getPresetSlug(),
        preset != null ? preset.getName() : null,
        preset != null ? preset.getStyle() : null,
        preset != null ? preset.getMood() : null,
        preset != null ? preset.getPhilosophy() : null,
        preset != null ? preset.getKeyElements() : List.of(),
        preset != null ? preset.getColorPalette() : List.of(),
        preset != null ? preset.getPrompt() : null,
        task.getCreditsSpent(),
        task.getResolution() != null ? task.getResolution().getCode() : null,
        promptService.buildOperatorPrompt(task.getPresetSlug(), task.getCustomPrompt()));
  }

  @Transactional
  public void completeManualTask(
      String taskId, String finalImagePath, String description, String style, String mood,
      List<String> colorPalette, List<String> keyElements, List<String> productIds) {
    int updated = taskRepository.updateStatusIfCurrent(taskId, TaskStatus.AWAITING_OPERATOR, TaskStatus.COMPLETED);
    if (updated == 0) {
      throw new BusinessException(
          "Task is not awaiting an operator (already completed/rejected, or unknown)",
          ErrorCodes.MANUAL_TASK_ALREADY_RESOLVED);
    }

    DesignTask task = taskRepository.findByTaskId(taskId)
        .orElseThrow(() -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));

    task.setFinalImagePath(finalImagePath);
    task.setCompletedAt(LocalDateTime.now());
    if (description != null) task.setDescription(description);
    if (style != null) task.setStyle(style);
    if (mood != null) task.setMood(mood);
    if (colorPalette != null) task.setColorPaletteJson(toJson(colorPalette));
    if (keyElements != null) task.setKeyElementsJson(toJson(keyElements));

    List<Product> attachedProducts = List.of();
    if (productIds != null && !productIds.isEmpty()) {
      // Stored the same shape ProductMatchingService/TaskProcessor use for the AI path
      // (raw Product entities, serialized as-is) so DesignResponse's generic
      // Map-based parseSuggestedProducts(...) picks these up with no changes on the
      // read side - the result carousel and "send list to email" flow just work.
      attachedProducts = productIds.stream()
          .map(productRepository::findByProductId)
          .flatMap(Optional::stream)
          .toList();
      if (!attachedProducts.isEmpty()) {
        task.setProductsJson(toJson(attachedProducts));
      }
    }
    taskRepository.save(task);

    // Not the plain notifyCompletion - notifyBatchCompleted also saves a gallery
    // entry when customPrompt is set, exactly like a normal completion would. It also
    // sends the combined design-completed email (image + products + cost + PDF) via
    // NotificationManager - a manual completion needs no separate email logic here.
    designGeneratorService.notifyBatchCompleted(taskId, finalImagePath, task);

    log.info("Manual task completed: taskId={}", taskId);
  }

  @Transactional
  public void rejectManualTask(String taskId, String reason) {
    int updated = taskRepository.updateStatusIfCurrent(taskId, TaskStatus.AWAITING_OPERATOR, TaskStatus.FAILED);
    if (updated == 0) {
      throw new BusinessException(
          "Task is not awaiting an operator (already completed/rejected, or unknown)",
          ErrorCodes.MANUAL_TASK_ALREADY_RESOLVED);
    }

    DesignTask task = taskRepository.findByTaskId(taskId)
        .orElseThrow(() -> new BusinessException("Task not found: " + taskId, ErrorCodes.TASK_NOT_FOUND));

    task.setError(reason);
    task.setCompletedAt(LocalDateTime.now());
    taskRepository.save(task);

    designGeneratorService.notifyBatchFailed(taskId, reason);

    if (task.getUserId() != null) {
      if (task.getCreditsSpent() != null && task.getCreditsSpent() > 0) {
        creditService.refund(
            task.getUserId(), task.getCreditsSpent(), taskId, "Manual generation rejected: " + taskId);
      } else {
        userRepository.restoreFreeManualGeneration(task.getUserId());
        freeGenerationLimiter.release(task.getUserId());
      }
    }
    log.info("Manual task rejected: taskId={}, reason={}", taskId, reason);
  }

  private String toJson(Object value) {
    if (value == null) {
      return null;
    }
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception e) {
      log.warn("Failed to serialize manual-task field to JSON", e);
      return null;
    }
  }

  public record ManualTaskSummary(
      String taskId,
      String userId,
      LocalDateTime createdAt,
      String imageUrl,
      String customPrompt,
      String presetSlug,
      String presetName,
      String style,
      String mood,
      String philosophy,
      List<String> keyElements,
      List<String> colorPalette,
      String presetPrompt,
      Integer creditsSpent,
      String resolution,
      /** Ready-to-paste prompt for an external generator, built like the app's own (see {@link PromptService}). */
      String generationPrompt) {
  }
}
