package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.designgen.api.dto.request.DesignRequest;
import com.designgen.api.dto.response.DesignResponse;
import com.designgen.api.dto.response.PricingResponse;
import com.designgen.api.dto.response.TaskStatusResponse;
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.DesignGeneratorService;
import com.designgen.application.service.IdempotencyService;
import com.designgen.application.service.PresetService;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.GenerationMode;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/design")
@RequiredArgsConstructor
public class DesignController {

    private final DesignGeneratorService designService;
    private final CurrentUserProvider currentUserProvider;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;
    private final PresetService presetService;
    private final ImageGenerationTool imageGenerationTool;

    /** Off in the cloud (single-process deployment without a relax queue): mode=Relax requests are rejected. */
    @Value("${queue.relax.enabled:true}")
    private boolean relaxEnabled;

    /**
     * Error codes for pre-flight policy rejections (checked synchronously before
     * any provider call, in the {@code taskProcessor.processTask()} try block)
     * rather than downstream generation failures. When the synchronous path
     * (tests / {@code design.local.async=false}) hits one of these, the request
     * should get a 4xx, not a 200 describing a FAILED task.
     */
    private static final Set<String> REJECTION_ERROR_CODES = Set.of(
            ErrorCodes.QUOTA_EXCEEDED, ErrorCodes.RESOLUTION_NOT_ALLOWED, ErrorCodes.INSUFFICIENT_CREDITS);

    /**
     * Raw generation-cost constants (public, no auth) - lets clients preview a price without
     * hardcoding a copy of these numbers by hand. Display-only: the backend always recomputes
     * the real charge itself at generation time, this can never affect what's actually billed.
     */
    @GetMapping("/pricing")
    public ResponseEntity<PricingResponse> getPricing() {
        return ResponseEntity.ok(PricingResponse.from(imageGenerationTool.getPricingConfig()));
    }

    @PostMapping("/generate")
    public ResponseEntity<DesignResponse> generateDesign(
            @Valid @RequestBody DesignRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {

        if (!relaxEnabled && GenerationMode.RELAX == request.getMode()) {
            // RELAX (Google Batch) was replaced by operator-fulfilled manual generation; with the relax
            // queue/consumer switched off such a task would sit in a queue nobody reads.
            throw new BusinessException("Relax mode is not available", ErrorCodes.INVALID_INPUT);
        }

        String userId = currentUserProvider.getCurrentUserId();

        String cachedResponse = idempotencyService.getExistingResponse(userId, idempotencyKey);
        if (cachedResponse != null) {
            try {
                DesignResponse cached = objectMapper.readValue(cachedResponse, DesignResponse.class);
                log.info("Returning idempotent response: userId={}, key={}, taskId={}",
                        userId, idempotencyKey, cached.getTaskId());
                return responseFor(cached);
            } catch (Exception e) {
                log.warn("Failed to deserialize cached idempotency response, proceeding with new request", e);
            }
        }

        if (!idempotencyService.tryAcquire(userId, idempotencyKey)) {
            log.warn("Idempotency key already in progress: userId={}, key={}", userId, idempotencyKey);
            return ResponseEntity.status(409).build();
        }

        DesignState state = designService.generateDesign(
                userId, request.getImagePath(), request.getCustomPrompt(),
                request.getPresetSlug(), request.getResolution(), request.getMode());

        DesignResponse response = withPresetName(DesignResponse.from(state));
        idempotencyService.storeResponse(userId, idempotencyKey, response);

        return responseFor(response);
    }

    private ResponseEntity<DesignResponse> responseFor(DesignResponse response) {
        if ("FAILED".equals(response.getStatus())
                && response.getErrorCode() != null
                && REJECTION_ERROR_CODES.contains(response.getErrorCode())) {
            return ResponseEntity.badRequest().body(response);
        }
        return "PENDING".equals(response.getStatus())
                ? ResponseEntity.accepted().body(response)
                : ResponseEntity.ok(response);
    }

    @GetMapping("/task/{taskId}")
    public ResponseEntity<DesignResponse> getTaskStatus(@PathVariable String taskId) {
        log.info("Get task status: taskId={}", taskId);
        DesignState state = designService.getTaskStatus(taskId);
        return ResponseEntity.ok(withPresetName(DesignResponse.from(state)));
    }

    /**
     * {@code style} is the broader style-family taxonomy value and can be shared
     * across presets with different display names (e.g. "Французский Шик" has
     * style "Классический"), so the result screen shows the preset's own name
     * when one is available, falling back to style for custom-prompt generations.
     */
    private DesignResponse withPresetName(DesignResponse response) {
        if (response != null && response.getPresetSlug() != null) {
            presetService.getPresetName(response.getPresetSlug()).ifPresent(response::setPresetName);
        }
        return response;
    }

    @GetMapping("/task/{taskId}/status")
    public ResponseEntity<TaskStatusResponse> getTaskSimpleStatus(@PathVariable String taskId) {
        log.info("Get simple task status: taskId={}", taskId);
        DesignState state = designService.getTaskStatus(taskId);
        Object progressVal = state.getData().get("progress");
        int progress = progressVal instanceof Integer ? (Integer) progressVal
                : (state.getTotalSteps() > 0 ? (state.getCurrentStep() * 100) / state.getTotalSteps() : 0);
        return ResponseEntity.ok(
                TaskStatusResponse.builder()
                        .taskId(state.getTaskId())
                        .status(state.getStatus().name())
                        .progress(progress)
                        .error(state.getError())
                        .errorCode(state.getErrorCode())
                        .finalImagePath(state.getFinalImagePath())
                        .build());
    }

    @PostMapping("/task/{taskId}/boost")
    public ResponseEntity<Void> boostTask(@PathVariable String taskId) {
        String userId = currentUserProvider.getCurrentUserId();
        log.info("Boost task to FAST: taskId={}, userId={}", taskId, userId);
        designService.boostTask(taskId, userId);
        return ResponseEntity.ok().build();
    }
}
