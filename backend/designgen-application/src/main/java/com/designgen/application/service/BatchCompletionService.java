package com.designgen.application.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.application.tools.ImageGenerationTool.BatchImageResult;
import com.designgen.application.tools.ImageGenerationTool.BatchJobCheckResult;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class BatchCompletionService {

    private final TaskRepository taskRepository;
    private final com.designgen.application.tools.ImageGenerationTool imageGenerationTool;
    private final CreditManager creditManager;
    private final DesignGeneratorService designGeneratorService;

    @Transactional
    public void processBatchResults(BatchJobCheckResult result) {
        if (result.results() == null) {
            log.error("Batch succeeded but no results");
            return;
        }
        for (BatchImageResult r : result.results()) {
            taskRepository.findByTaskId(r.taskId()).ifPresent(task ->
                    processSingleResult(r, task));
        }
    }

    @Transactional
    public void processSingleResult(BatchImageResult r, DesignTask task) {
        String taskId = task.getTaskId();

        if (r.imagePath() != null) {
            Resolution resolution = Resolution.fromCode(r.resolution());
            GenerationMode mode = GenerationMode.fromCode(r.mode());
            boolean spent = imageGenerationTool.spendCreditsForBatch(r.userId(), resolution, mode, task.getPresetSlug());
            int cost = imageGenerationTool.calculateBatchCost(resolution, mode, task.getPresetSlug());

            if (!spent) {
                log.warn("Batch task {} not completed: insufficient credits for user {}", taskId, r.userId());
                task.setStatus(TaskStatus.FAILED);
                task.setError("Недостаточно кредитов для списания за генерацию");
                task.setCompletedAt(LocalDateTime.now());
                taskRepository.save(task);
                designGeneratorService.notifyBatchFailed(taskId,
                        "Недостаточно кредитов для списания за генерацию");
                return;
            }

            creditManager.recordUsage(r.userId(), cost, false);

            task.setFinalImagePath(r.imagePath());
            task.setStatus(TaskStatus.COMPLETED);
            task.setCompletedAt(LocalDateTime.now());
            task.setCreditsSpent(cost);
            taskRepository.save(task);

            designGeneratorService.notifyBatchCompleted(taskId, r.imagePath(), task);
        } else {
            String error = r.error() != null ? r.error() : "No image in batch response";
            task.setStatus(TaskStatus.FAILED);
            task.setError(error);
            task.setCompletedAt(LocalDateTime.now());
            taskRepository.save(task);

            designGeneratorService.notifyBatchFailed(taskId, error);
        }
    }

    @Transactional
    public void markTasksFailed(List<DesignTask> tasks, String error) {
        for (DesignTask task : tasks) {
            task.setStatus(TaskStatus.FAILED);
            task.setError(error);
            task.setCompletedAt(LocalDateTime.now());
            taskRepository.save(task);
            designGeneratorService.notifyBatchFailed(task.getTaskId(), error);
        }
    }
}
