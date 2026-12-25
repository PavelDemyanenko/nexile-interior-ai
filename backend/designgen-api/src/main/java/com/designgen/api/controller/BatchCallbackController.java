package com.designgen.api.controller;

import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.application.service.BatchCompletionService;
import com.designgen.application.tools.ImageGenerationTool.BatchJobCheckResult;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.application.tools.ImageGenerationTool;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/internal")
@RequiredArgsConstructor
public class BatchCallbackController {

    private final ImageGenerationTool imageGenerationTool;
    private final TaskRepository taskRepository;
    private final BatchCompletionService batchCompletionService;

    @Value("${design.batch.webhook-secret:}")
    private String webhookSecret;

    @PostMapping("/batch-callback/{secret}")
    public ResponseEntity<Void> handleBatchCallback(
            @PathVariable String secret,
            @RequestHeader(value = "X-Webhook-Secret", required = false) String headerSecret,
            @RequestBody Map<String, Object> payload) {

        if (webhookSecret == null || webhookSecret.isBlank()) {
            log.error("Batch callback received but webhook secret is not configured");
            return ResponseEntity.internalServerError().build();
        }
        if (!constantTimeEquals(webhookSecret, secret) && !constantTimeEquals(webhookSecret, headerSecret)) {
            log.warn("Batch callback received with invalid secret");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        String batchJobName = extractBatchJobName(payload);
        if (batchJobName == null) {
            log.warn("Batch callback received without batchJobName");
            return ResponseEntity.badRequest().build();
        }

        log.info("Batch callback received for job: {}", batchJobName);

        try {
            BatchJobCheckResult result = imageGenerationTool.checkBatchJob(batchJobName);

            switch (result.status()) {
                case SUCCEEDED -> batchCompletionService.processBatchResults(result);
                case FAILED -> handleFailed(batchJobName, result.error());
                case RUNNING -> log.info("Batch callback received but job still running: {}", batchJobName);
            }

            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("Error processing batch callback for job: {}", batchJobName, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    private void handleFailed(String batchJobName, String error) {
        log.error("Batch job failed: {}, error: {}", batchJobName, error);
        List<DesignTask> relaxTasks = taskRepository.findByStatusAndBatchJobName(TaskStatus.RELAX, batchJobName);
        batchCompletionService.markTasksFailed(relaxTasks, error);
    }

    @SuppressWarnings("unchecked")
    private String extractBatchJobName(Map<String, Object> payload) {
        Object name = payload.get("name");
        if (name != null) {
            return name.toString();
        }

        Object userMeta = payload.get("userMetadata");
        if (userMeta instanceof Map) {
            Object jobName = ((Map<String, Object>) userMeta).get("batchJobName");
            if (jobName != null) {
                return jobName.toString();
            }
        }

        return null;
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        byte[] expectedBytes = expected.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] actualBytes = actual.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expectedBytes, actualBytes);
    }
}
