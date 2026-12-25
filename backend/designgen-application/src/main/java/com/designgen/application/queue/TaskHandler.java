package com.designgen.application.queue;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.designgen.application.service.DesignGeneratorService;
import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskHandler {

    private final DesignGeneratorService designGeneratorService;
    private final TaskRepository taskRepository;
    private final StringRedisTemplate redisTemplate;

    private static final String LOCK_PREFIX = "task:lock:";
    private static final Duration LOCK_TTL = Duration.ofMinutes(10);

    public void handleTask(TaskCreatedEvent event) {
        log.info("Processing task event: taskId={}", event.getTaskId());

        if (isDuplicate(event.getTaskId())) {
            log.info("Task {} already processed, acknowledging duplicate SQS message", event.getTaskId());
            return;
        }

        String lockKey = LOCK_PREFIX + event.getTaskId();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", LOCK_TTL);
        if (!Boolean.TRUE.equals(acquired)) {
            log.warn("Task {} is already being processed by another worker, acknowledging duplicate", event.getTaskId());
            return;
        }

        try {
            designGeneratorService.processTask(event.getTaskId());
            log.info("Task {} processed successfully", event.getTaskId());
        } catch (Exception e) {
            log.error("Error processing task {}", event.getTaskId(), e);
        } finally {
            redisTemplate.delete(lockKey);
        }
    }

    private boolean isDuplicate(String taskId) {
        return taskRepository.findByTaskId(taskId)
                .map(this::isAlreadyProcessed)
                .orElse(false);
    }

    private boolean isAlreadyProcessed(DesignTask task) {
        TaskStatus status = task.getStatus();
        return status == TaskStatus.PROCESSING
                || status == TaskStatus.COMPLETED
                || status == TaskStatus.FAILED;
    }
}
