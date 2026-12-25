package com.designgen.application.queue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.designgen.application.ai.AiGateway;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class BatchAggregator {

    private final AiGateway aiGateway;
    private final TaskRepository taskRepository;

    @Value("${spring.ai.model.image:gemini-2.5-flash-image}")
    private String imageModel;

    @Value("${design.batch.max-requests:50}")
    private int maxRequests;

    @Value("${design.batch.webhook-url:}")
    private String webhookUrl;

    @Value("${design.batch.webhook-secret:}")
    private String webhookSecret;

    @Value("${spring.ai.image.temperature:0.9}")
    private float imageTemperature;

    private final ConcurrentLinkedQueue<PendingRequest> pending = new ConcurrentLinkedQueue<>();
    private final ReentrantLock flushLock = new ReentrantLock();
    private final AtomicBoolean flushing = new AtomicBoolean(false);

    public BatchAggregator(AiGateway aiGateway, TaskRepository taskRepository) {
        this.aiGateway = aiGateway;
        this.taskRepository = taskRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverPendingOnStartup() {
        List<DesignTask> orphans = taskRepository.findByStatusAndMode(TaskStatus.RELAX, GenerationMode.RELAX);
        int requeued = 0;
        int failed = 0;
        for (DesignTask task : orphans) {
            if (task.getMetadata("batchJobName") != null) {
                continue;
            }
            String prompt = task.getMetadata("batchPrompt");
            if (prompt != null && task.getResolution() != null && task.getMode() != null) {
                pending.add(new PendingRequest(
                        task.getTaskId(), task.getUserId(), prompt,
                        task.getResolution(), task.getMode()));
                log.info("Re-queued RELAX task {} for batch submission (recovery)", task.getTaskId());
                requeued++;
            } else {
                task.setStatus(TaskStatus.FAILED);
                task.setError("Worker restarted before batch submission and no prompt was stored. Please retry.");
                taskRepository.save(task);
                log.warn("Task {} could not be recovered (no batchPrompt in metadata)", task.getTaskId());
                failed++;
            }
        }
        if (requeued > 0) {
            log.info("Recovered {} RELAX tasks, re-queued for batch submission", requeued);
        }
        if (failed > 0) {
            log.warn("Failed {} unrecoverable RELAX tasks (no batchPrompt metadata)", failed);
        }
    }

    public void submit(String taskId, String userId, String prompt,
                                     Resolution resolution, GenerationMode mode) {
        taskRepository.findByTaskId(taskId).ifPresent(task -> {
            task.addMetadata("batchPrompt", prompt);
            taskRepository.save(task);
        });

        pending.add(new PendingRequest(taskId, userId, prompt, resolution, mode));

        int size = pending.size();
        log.info("Batch request queued: taskId={}, pending size={}/{}", taskId, size, maxRequests);
        if (size >= maxRequests) {
            flush();
        }
    }

    public void flushPending() {
        if (!pending.isEmpty()) {
            flush();
        }
    }

    public void flush() {
        if (!flushing.compareAndSet(false, true)) {
            return;
        }
        List<PendingRequest> batch = null;
        try {
            flushLock.lock();
            try {
                if (pending.isEmpty()) {
                    return;
                }
                batch = new ArrayList<>();
                PendingRequest pr;
                while ((pr = pending.poll()) != null) {
                    batch.add(pr);
                }
            } finally {
                flushLock.unlock();
            }

            log.info("Flushing batch: {} requests", batch.size());

            List<AiGateway.BatchItem> items = new ArrayList<>();
            for (PendingRequest r : batch) {
                items.add(new AiGateway.BatchItem(
                        r.taskId(),
                        r.prompt(),
                        Map.of(
                                "taskId", r.taskId(),
                                "userId", r.userId() != null ? r.userId() : "",
                                "resolution", r.resolution().getCode(),
                                "mode", r.mode().getCode()
                        ),
                        r.resolution()));
            }

            AiGateway.BatchRequest batchRequest = new AiGateway.BatchRequest(
                    "designgen-batch-" + java.util.UUID.randomUUID(),
                    items,
                    webhookUrl,
                    webhookSecret,
                    imageTemperature,
                    imageModel);

            AiGateway.BatchJobResult jobResult = aiGateway.submitBatch(batchRequest);
            String jobName = jobResult.jobName();

            log.info("Batch job created: {}, requests: {}", jobName, batch.size());

            for (PendingRequest r : batch) {
                taskRepository.findByTaskId(r.taskId()).ifPresent(task -> {
                    task.addMetadata("batchJobName", jobName);
                    taskRepository.save(task);
                });
            }

        } catch (Exception e) {
            log.warn("Failed to flush batch of {} requests", batch != null ? batch.size() : 0, e);
            if (batch != null) {
                for (PendingRequest r : batch) {
                    try {
                        taskRepository.findByTaskId(r.taskId()).ifPresent(task -> {
                            task.setStatus(TaskStatus.FAILED);
                            task.setError("Batch submission failed: " + e.getMessage());
                            taskRepository.save(task);
                        });
                    } catch (Exception inner) {
                        log.error("Failed to mark task {} as FAILED after batch flush failure", r.taskId(), inner);
                    }
                }
            }
        } finally {
            flushing.set(false);
        }
    }

    public record PendingRequest(String taskId, String userId, String prompt,
                                  Resolution resolution, GenerationMode mode) {}
}
