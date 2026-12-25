package com.designgen.application.service;

import org.springframework.stereotype.Service;

import com.designgen.application.graph.DesignState;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * TEMPORARY: while no operators are available, the two "manual" generation endpoints (the one-time free claim and the
 * paid "Economy" one) are fulfilled by the regular AI pipeline instead of an operator
 * ({@code manual.auto-process.enabled=true}). For the client nothing changes - same endpoints, same prices, the app needs
 * no new release - only the result arrives in about a minute instead of hours.
 *
 * <p>Credits are settled exactly like the manual flow did, and the AI pipeline charges nothing on top (the task is marked
 * prepaid, see {@link PrepaidTaskSettlement}):
 * <ul>
 *   <li>free claim: 0 CR, the per-account claim and the daily/device limits apply as before;</li>
 *   <li>paid: the manual price is spent at submission.</li>
 * </ul>
 * If the task cannot be started, the claim/spend is reverted here; if the generation fails later,
 * {@link PrepaidTaskSettlement} refunds the credits or restores the free right.
 *
 * <p>Deliberately not {@code @Transactional}: the task row must be committed before the queue consumer picks it up,
 * exactly like in the regular {@code /design/generate} path.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ManualAutoFulfilment {

  private final UserRepository userRepository;
  private final PresetRepository presetRepository;
  private final ImageGenerationTool imageGenerationTool;
  private final CreditService creditService;
  private final QuotaValidator quotaValidator;
  private final FreeGenerationLimiter freeGenerationLimiter;
  private final DesignGeneratorService designGeneratorService;

  /** Free (0 CR) one-time generation, fulfilled by the AI pipeline. Returns the task id. */
  public String startFree(
      String userId, String imagePath, String presetSlug, String customPrompt, String deviceId) {
    if (!userRepository.existsByUserId(userId)) {
      throw new BusinessException(
          "A registered account is required for the free manual generation", ErrorCodes.ACCOUNT_REQUIRED);
    }
    if (userRepository.claimFreeManualGeneration(userId) == 0) {
      throw new BusinessException(
          "Free manual generation already used", ErrorCodes.MANUAL_GENERATION_ALREADY_USED);
    }
    try {
      freeGenerationLimiter.acquire(userId, deviceId);
    } catch (RuntimeException e) {
      userRepository.restoreFreeManualGeneration(userId);
      throw e;
    }

    try {
      String taskId = submit(userId, imagePath, presetSlug, customPrompt, Resolution.RES_1K, 0);
      log.info("Free manual generation fulfilled by the AI pipeline: userId={}, taskId={}", userId, taskId);
      return taskId;
    } catch (RuntimeException e) {
      userRepository.restoreFreeManualGeneration(userId);
      freeGenerationLimiter.release(userId);
      throw e;
    }
  }

  /** Paid "Economy" generation: the manual price is spent now, the AI pipeline charges nothing more. */
  public String startPaid(
      String userId, String imagePath, String presetSlug, String customPrompt, Resolution resolution) {
    quotaValidator.validateResolution(userId, resolution);

    boolean premium = presetSlug != null
        && presetRepository.findBySlug(presetSlug).map(DesignPreset::getPremium).orElse(false);
    int price = imageGenerationTool.calculateManualGenerationCost(resolution, premium);
    if (!creditService.hasEnoughCredits(userId, price)) {
      throw new BusinessException(
          "Insufficient credits for manual generation. Cost: " + price, ErrorCodes.INSUFFICIENT_CREDITS);
    }
    if (!creditService.spend(userId, price, null, "Manual paid generation")) {
      throw new BusinessException(
          "Insufficient credits for manual generation. Cost: " + price, ErrorCodes.INSUFFICIENT_CREDITS);
    }

    try {
      String taskId = submit(userId, imagePath, presetSlug, customPrompt, resolution, price);
      log.info("Paid manual generation fulfilled by the AI pipeline: userId={}, taskId={}, price={}",
          userId, taskId, price);
      return taskId;
    } catch (RuntimeException e) {
      creditService.refund(userId, price, null, "Manual paid generation could not be started");
      throw e;
    }
  }

  private String submit(
      String userId, String imagePath, String presetSlug, String customPrompt, Resolution resolution, int paid) {
    DesignState state = designGeneratorService.submitPrepaid(
        userId, imagePath, customPrompt, presetSlug, resolution, paid);
    if (state.getTaskId() == null) {
      throw new BusinessException("Generation could not be started", ErrorCodes.GENERATION_FAILED);
    }
    return state.getTaskId();
  }
}
