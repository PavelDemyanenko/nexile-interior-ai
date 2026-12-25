package com.designgen.application.queue;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.designgen.application.service.BatchCompletionService;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.application.tools.ImageGenerationTool.BatchImageResult;
import com.designgen.application.tools.ImageGenerationTool.BatchJobCheckResult;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("${queue.consumer.enabled:false} == true and ${queue.relax.enabled:true} == true"
        + " and '${queue.provider:yandex-mq}' == 'yandex-mq'")
public class BatchFallbackScheduler {

    private final TaskRepository taskRepository;
    private final ImageGenerationTool imageGenerationTool;
    private final BatchCompletionService batchCompletionService;

    @Value("${design.batch.fallback-minutes:20}")
    private int fallbackMinutes;

    @Scheduled(fixedDelayString = "${design.batch.fallback-interval-seconds:300}", timeUnit = java.util.concurrent.TimeUnit.SECONDS)
    public void checkStaleRelaxTasks() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(fallbackMinutes);
        List<DesignTask> staleTasks = taskRepository.findByStatusAndStartedAtBefore(TaskStatus.RELAX, threshold);

        if (staleTasks.isEmpty()) return;

        log.info("Fallback: checking {} stale RELAX tasks (older than {} min)", staleTasks.size(), fallbackMinutes);

        for (DesignTask task : staleTasks) {
            String batchJobName = task.getMetadata("batchJobName");
            if (batchJobName == null) {
                log.warn("Stale RELAX task {} has no batchJobName in metadata", task.getTaskId());
                continue;
            }

            try {
                BatchJobCheckResult result = imageGenerationTool.checkBatchJob(batchJobName);

                switch (result.status()) {
                    case SUCCEEDED -> handleSucceeded(task, result);
                    case FAILED -> handleFailed(task, result.error());
                    case RUNNING -> log.debug("Fallback: batch job still running for task: {}", task.getTaskId());
                }
            } catch (Exception e) {
                log.error("Fallback: error checking batch job for task: {}", task.getTaskId(), e);
            }
        }
    }

    private void handleSucceeded(DesignTask task, BatchJobCheckResult result) {
        if (result.results() == null) {
            log.error("Fallback: batch succeeded but no results for task: {}", task.getTaskId());
            return;
        }

        String taskId = task.getTaskId();

        for (BatchImageResult r : result.results()) {
            if (!taskId.equals(r.taskId())) continue;
            batchCompletionService.processSingleResult(r, task);
            break;
        }
    }

    private void handleFailed(DesignTask task, String error) {
        log.error("Fallback: batch job failed for task: {}, error: {}", task.getTaskId(), error);
        batchCompletionService.markTasksFailed(List.of(task), error);
    }
}
