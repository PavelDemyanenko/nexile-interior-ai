package com.designgen.application.queue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.designgen.application.service.CreditManager;
import com.designgen.application.service.PrepaidTaskSettlement;
import com.designgen.application.service.NotificationManager;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Fails generation tasks that never finished: a queue message that keeps failing is moved to the
 * dead-letter queue by the queue itself after a few attempts, but nothing tells the user - the task
 * would sit in {@code PENDING}/{@code PROCESSING} forever. Anything older than
 * {@code design.task.stuck-timeout-minutes} is failed, refunded (if credits were somehow already
 * charged) and the user is notified. {@code AWAITING_OPERATOR} (manual generation) is never touched:
 * it legitimately waits for hours. Idempotent - only non-terminal tasks are selected.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "design.task.reaper.enabled", havingValue = "true", matchIfMissing = true)
public class StuckTaskReaper {

    private final TaskRepository taskRepository;
    private final CreditManager creditManager;
    private final NotificationManager notificationManager;
    private final PrepaidTaskSettlement prepaidSettlement;

    @Value("${design.task.stuck-timeout-minutes:20}")
    private int stuckTimeoutMinutes;

    /** With Relax off nothing consumes RELAX tasks either, so they are reaped like the rest. */
    @Value("${queue.relax.enabled:true}")
    private boolean relaxEnabled;

    @Scheduled(fixedDelayString = "${design.task.reaper-interval-seconds:120}",
            timeUnit = java.util.concurrent.TimeUnit.SECONDS)
    public void reapStuckTasks() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(stuckTimeoutMinutes);
        List<TaskStatus> statuses = new ArrayList<>(List.of(TaskStatus.PENDING, TaskStatus.PROCESSING));
        if (!relaxEnabled) {
            statuses.add(TaskStatus.RELAX);
        }
        for (TaskStatus status : statuses) {
            for (DesignTask task : taskRepository.findByStatusAndUpdatedAtBefore(status, threshold)) {
                try {
                    fail(task);
                } catch (Exception e) {
                    log.error("Failed to reap stuck task {}", task.getTaskId(), e);
                }
            }
        }
    }

    void fail(DesignTask task) {
        log.warn("Task {} stuck in {} (last update {}), failing it", task.getTaskId(), task.getStatus(), task.getUpdatedAt());
        boolean wasFast = GenerationMode.RELAX != task.getMode();
        task.setStatus(TaskStatus.FAILED);
        task.setError("Generation did not finish in time");
        task.setErrorCode(ErrorCodes.GENERATION_FAILED);
        taskRepository.save(task);

        if (PrepaidTaskSettlement.isPrepaid(task)) {
            prepaidSettlement.settleFailure(task);
        } else {
            Integer spent = task.getCreditsSpent();
            if (spent != null && spent > 0 && task.getUserId() != null) {
                creditManager.refundGeneration(task.getUserId(), spent, wasFast);
            }
        }
        notificationManager.notifyFailure(task.getTaskId(), task.getError());
    }
}
