package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.designgen.api.dto.request.ManualGenerationRequest;
import com.designgen.api.dto.response.ManualEligibilityResponse;
import com.designgen.api.dto.response.ManualGenerationResponse;
import com.designgen.application.service.ManualAutoFulfilment;
import com.designgen.application.service.ManualGenerationService;
import com.designgen.domain.model.TaskStatus;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * User-facing side of the one free (0 CR) manually-fulfilled generation - see
 * {@code ManualGenerationService} and {@link ManualTaskAdminController} (the
 * operator side, a separate ADMIN-only controller not gated by this feature
 * flag).
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/design/generate-free-manual")
@RequiredArgsConstructor
public class ManualGenerationController {

  private final ManualGenerationService manualGenerationService;
  private final ManualAutoFulfilment manualAutoFulfilment;
  private final CurrentUserProvider currentUserProvider;

  @Value("${manual.free-generation.enabled:false}")
  private boolean freeManualGenerationEnabled;

  /** TEMPORARY: fulfil "manual" generations with the AI pipeline (no operators); see {@link ManualAutoFulfilment}. */
  @Value("${manual.auto-process.enabled:false}")
  private boolean autoProcess;

  private void requireFreeManualGenerationEnabled() {
    if (!freeManualGenerationEnabled) {
      throw new BusinessException("Free manual generation is not available yet", ErrorCodes.FEATURE_DISABLED);
    }
  }

  @GetMapping("/eligibility")
  public ResponseEntity<ManualEligibilityResponse> eligibility() {
    String userId = currentUserProvider.getCurrentUserId();
    boolean available = freeManualGenerationEnabled && manualGenerationService.isEligible(userId);
    return ResponseEntity.ok(ManualEligibilityResponse.builder().available(available).build());
  }

  @PostMapping
  public ResponseEntity<ManualGenerationResponse> generateFreeManual(
      @Valid @RequestBody ManualGenerationRequest request,
      @org.springframework.web.bind.annotation.RequestHeader(value = "X-Device-Id", required = false) String deviceId) {
    requireFreeManualGenerationEnabled();
    String userId = currentUserProvider.getCurrentUserId();
    log.info("Free manual generation requested: userId={}, presetSlug={}", userId, request.getPresetSlug());

    if (autoProcess) {
      String taskId = manualAutoFulfilment.startFree(
          userId, request.getImagePath(), request.getPresetSlug(), request.getCustomPrompt(), deviceId);
      return ResponseEntity.accepted().body(
          ManualGenerationResponse.builder().taskId(taskId).status(TaskStatus.PENDING.name()).build());
    }

    String taskId = manualGenerationService.claimFreeGeneration(
        userId, request.getImagePath(), request.getPresetSlug(), request.getCustomPrompt(), deviceId);

    return ResponseEntity.accepted().body(
        ManualGenerationResponse.builder()
            .taskId(taskId)
            .status(TaskStatus.AWAITING_OPERATOR.name())
            .build());
  }
}
