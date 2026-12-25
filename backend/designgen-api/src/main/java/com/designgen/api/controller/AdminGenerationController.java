package com.designgen.api.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.application.service.AdminGenerationService;
import com.designgen.application.service.AdminGenerationService.GenerationView;
import com.designgen.application.service.AdminGenerationService.Summary;
import com.designgen.domain.model.TaskStatus;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;

/**
 * Read-only admin overview of all users' generations with their results (the website's "all generations" page).
 * ADMIN role only, like {@link ManualTaskAdminController}.
 */
@RestController
@RequestMapping("/api/v1/admin/generations")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminGenerationController {

  private final AdminGenerationService adminGenerationService;

  /** Newest first; {@code status} narrows by task status, {@code email} by a part of the user's email. */
  @GetMapping
  public ResponseEntity<Page<GenerationView>> list(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String email) {
    return ResponseEntity.ok(adminGenerationService.list(parseStatus(status), email, page, size));
  }

  /** Counts per status over the last {@code days} days. */
  @GetMapping("/summary")
  public ResponseEntity<Summary> summary(@RequestParam(defaultValue = "7") int days) {
    return ResponseEntity.ok(adminGenerationService.summary(days));
  }

  /**
   * Re-runs a manual generation that has no result (failed, or waiting for an operator) with the AI pipeline; the
   * user then receives the result as usual. Free/paid settlement: see {@code AdminGenerationService#retryWithAi}.
   */
  @PostMapping("/{taskId}/retry")
  public ResponseEntity<java.util.Map<String, String>> retry(@PathVariable String taskId) {
    return ResponseEntity.accepted().body(java.util.Map.of("taskId", adminGenerationService.retryWithAi(taskId),
        "status", TaskStatus.PENDING.name()));
  }

  private static TaskStatus parseStatus(String status) {
    if (status == null || status.isBlank()) {
      return null;
    }
    try {
      return TaskStatus.valueOf(status.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new BusinessException("Unknown status: " + status, ErrorCodes.INVALID_INPUT);
    }
  }
}
