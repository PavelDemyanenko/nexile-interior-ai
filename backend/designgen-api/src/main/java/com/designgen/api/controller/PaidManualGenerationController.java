package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.designgen.api.dto.request.ManualGenerationRequest;
import com.designgen.api.dto.response.ManualGenerationResponse;
import com.designgen.application.service.ManualAutoFulfilment;
import com.designgen.application.service.ManualGenerationService;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * User-facing side of the paid, uncapped manually-fulfilled generation - RELAX's replacement
 * while Google Batch API can't be billed from this account. Separate endpoint (not reusing
 * {@link ManualGenerationController}'s {@code /generate-free-manual}) since the semantics differ:
 * this one charges credits upfront and has no per-account limit - see
 * {@code ManualGenerationService#claimPaidManualGeneration}.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/design/generate-manual")
@RequiredArgsConstructor
public class PaidManualGenerationController {

  private final ManualGenerationService manualGenerationService;
  private final ManualAutoFulfilment manualAutoFulfilment;
  private final CurrentUserProvider currentUserProvider;

  /** TEMPORARY: fulfil "manual" generations with the AI pipeline (no operators); see {@link ManualAutoFulfilment}. */
  @Value("${manual.auto-process.enabled:false}")
  private boolean autoProcess;

  @PostMapping
  public ResponseEntity<ManualGenerationResponse> generateManual(
      @Valid @RequestBody ManualGenerationRequest request) {
    String userId = currentUserProvider.getCurrentUserId();
    Resolution resolution = request.getResolution() != null ? request.getResolution() : Resolution.RES_1K;
    log.info("Paid manual generation requested: userId={}, presetSlug={}, resolution={}",
        userId, request.getPresetSlug(), resolution);

    if (autoProcess) {
      String taskId = manualAutoFulfilment.startPaid(
          userId, request.getImagePath(), request.getPresetSlug(), request.getCustomPrompt(), resolution);
      return ResponseEntity.accepted().body(
          ManualGenerationResponse.builder().taskId(taskId).status(TaskStatus.PENDING.name()).build());
    }

    String taskId = manualGenerationService.claimPaidManualGeneration(
        userId, request.getImagePath(), request.getPresetSlug(), request.getCustomPrompt(), resolution);

    return ResponseEntity.accepted().body(
        ManualGenerationResponse.builder()
            .taskId(taskId)
            .status(TaskStatus.AWAITING_OPERATOR.name())
            .build());
  }
}
