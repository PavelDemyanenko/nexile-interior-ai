package com.designgen.api.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.designgen.api.dto.request.ManualTaskRejectRequest;
import com.designgen.api.dto.response.ManualTaskSummaryResponse;
import com.designgen.application.service.ManualGenerationService;
import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Operator side of the free manual generation queue - list pending requests and
 * complete or reject them. Under its own {@code /api/v1/admin/**} prefix, NOT
 * {@code /api/v1/internal/**} (that one is {@code permitAll()}, meant for a
 * webhook-secret callback, not authenticated staff). Gated only by
 * {@code hasRole('ADMIN')} - deliberately NOT by
 * {@code manual.free-generation.enabled}, so an operator can still finish (or
 * reject) already-claimed tasks even while new claims are paused.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/admin/manual-tasks")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ManualTaskAdminController {

  private static final long MAX_FILE_SIZE = 20 * 1024 * 1024; // 20 MB

  private final ManualGenerationService manualGenerationService;
  private final StorageService storageService;

  @GetMapping
  public ResponseEntity<Page<ManualTaskSummaryResponse>> listPendingTasks(
      @PageableDefault(size = 20) Pageable pageable) {
    Page<ManualTaskSummaryResponse> page = manualGenerationService.listPendingTasks(pageable)
        .map(this::toResponse);
    return ResponseEntity.ok(page);
  }

  @GetMapping("/{taskId}")
  public ResponseEntity<ManualTaskSummaryResponse> getPendingTask(@PathVariable String taskId) {
    return ResponseEntity.ok(toResponse(manualGenerationService.getPendingTask(taskId)));
  }

  @PostMapping(value = "/{taskId}/complete", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<Void> complete(
      @PathVariable String taskId,
      @RequestParam("file") MultipartFile file,
      @RequestParam(required = false) String description,
      @RequestParam(required = false) String style,
      @RequestParam(required = false) String mood,
      @RequestParam(required = false) List<String> colorPalette,
      @RequestParam(required = false) List<String> keyElements,
      @RequestParam(required = false) List<String> productIds) {
    if (file.isEmpty()) {
      throw new IllegalArgumentException("File is empty");
    }
    if (file.getSize() > MAX_FILE_SIZE) {
      throw new IllegalArgumentException("File size exceeds 20 MB limit");
    }

    String contentType = file.getContentType() != null ? file.getContentType() : MediaType.IMAGE_JPEG_VALUE;
    String finalImagePath = String.format(
        "manual-results/%s/%s/%s%s", taskId, LocalDate.now(), UUID.randomUUID(), guessExtension(contentType));
    try {
      storageService.upload(finalImagePath, file.getBytes(), contentType);
    } catch (Exception e) {
      log.error("Manual result upload failed for task {}: {}", taskId, e.getMessage(), e);
      throw new IllegalStateException("Failed to upload result image", e);
    }

    manualGenerationService.completeManualTask(
        taskId, finalImagePath, description, style, mood, colorPalette, keyElements, productIds);
    return ResponseEntity.ok().build();
  }

  @PostMapping("/{taskId}/reject")
  public ResponseEntity<Void> reject(
      @PathVariable String taskId, @Valid @RequestBody ManualTaskRejectRequest request) {
    manualGenerationService.rejectManualTask(taskId, request.getReason());
    return ResponseEntity.ok().build();
  }

  private ManualTaskSummaryResponse toResponse(ManualGenerationService.ManualTaskSummary s) {
    return ManualTaskSummaryResponse.builder()
        .taskId(s.taskId())
        .userId(s.userId())
        .createdAt(s.createdAt())
        .imageUrl(s.imageUrl())
        .customPrompt(s.customPrompt())
        .presetSlug(s.presetSlug())
        .presetName(s.presetName())
        .style(s.style())
        .mood(s.mood())
        .philosophy(s.philosophy())
        .keyElements(s.keyElements())
        .colorPalette(s.colorPalette())
        .presetPrompt(s.presetPrompt())
        .creditsSpent(s.creditsSpent())
        .resolution(s.resolution())
        .generationPrompt(s.generationPrompt())
        .build();
  }

  private String guessExtension(String contentType) {
    return switch (contentType) {
      case MediaType.IMAGE_JPEG_VALUE, "image/jpg" -> ".jpg";
      case MediaType.IMAGE_PNG_VALUE -> ".png";
      case MediaType.IMAGE_GIF_VALUE -> ".gif";
      case "image/webp" -> ".webp";
      default -> "";
    };
  }
}
