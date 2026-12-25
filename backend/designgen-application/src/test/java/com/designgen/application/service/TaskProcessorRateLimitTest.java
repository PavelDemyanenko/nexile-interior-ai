package com.designgen.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.application.agent.DesignAgent;
import com.designgen.application.ai.RateLimitExhaustedException;
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.RedisProgressNotifier;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

/**
 * Unit tests for the rate-limit auto-switch behavior in {@link TaskProcessor}.
 *
 * <p>When {@link DesignAgent#processRequest} throws
 * {@link RateLimitExhaustedException} (propagated from
 * {@link com.designgen.application.ai.ThrottledAiGateway}), the task should
 * be auto-switched to RELAX mode instead of FAILED — no credits spent, no
 * gallery entry, user notified via WebSocket.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskProcessor rate-limit auto-switch unit tests")
class TaskProcessorRateLimitTest {

    @Mock private DesignAgent designAgent;
    @Mock private TaskRepository taskRepository;
    @Mock private GalleryService galleryService;
    @Mock private PresetService presetService;
    @Mock private QuotaValidator quotaValidator;
    @Mock private CreditManager creditManager;
    @Mock private NotificationManager notificationManager;
    @Mock private RedisProgressNotifier redisProgressNotifier;
    @Mock private ImageGenerationTool imageGenerationTool;

    private TaskProcessor taskProcessor;

    private static final String TASK_ID = "rate-limit-task-1";
    private static final String USER_ID = "user-1";

    @BeforeEach
    void setUp() {
        when(creditManager.hasEnoughCredits(anyString(), anyInt())).thenReturn(true);
        taskProcessor = new TaskProcessor(
                designAgent, taskRepository, galleryService, presetService,
                quotaValidator, creditManager, notificationManager, redisProgressNotifier,
                new com.fasterxml.jackson.databind.ObjectMapper(), imageGenerationTool,
                org.mockito.Mockito.mock(PrepaidTaskSettlement.class));
    }

    private DesignTask createFastTask() {
        DesignTask task = DesignTask.builder()
                .taskId(TASK_ID)
                .userId(USER_ID)
                .imagePath("/test/room.jpg")
                .resolution(Resolution.RES_2K)
                .mode(GenerationMode.FAST)
                .status(TaskStatus.PENDING)
                .build();
        when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));
        return task;
    }

    @Test
    @DisplayName("with Relax switched off a rate-limited task FAILS (no task parked in RELAX forever)")
    void rateLimitFailsTaskWhenRelaxDisabled() {
        org.springframework.test.util.ReflectionTestUtils.setField(taskProcessor, "relaxEnabled", false);
        DesignTask task = createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any())).thenThrow(new RateLimitExhaustedException("busy"));

        taskProcessor.processTask(TASK_ID);

        org.assertj.core.api.Assertions.assertThat(task.getStatus()).isEqualTo(TaskStatus.FAILED);
        verify(notificationManager).notifyFailure(eq(TASK_ID), anyString());
    }

    @Test
    @DisplayName("RateLimitExhaustedException in Fast mode → task auto-switched to RELAX")
    void rateLimitShouldAutoSwitchToRelax() {
        createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        DesignState result = taskProcessor.processTask(TASK_ID);

        assertEquals(TaskStatus.RELAX, result.getStatus(),
                "Task should be auto-switched to RELAX after rate limit hit");
        assertTrue((Boolean) result.getData().get("autoSwitched"),
                "autoSwitched flag should be set to true");
        assertTrue((Boolean) result.getData().get("rateLimited"),
                "rateLimited flag should be set to true");
    }

    @Test
    @DisplayName("Rate-limit auto-switch → task saved with RELAX status in DB")
    void rateLimitShouldSaveTaskAsRelax() {
        DesignTask task = createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        taskProcessor.processTask(TASK_ID);

        assertEquals(TaskStatus.RELAX, task.getStatus(),
                "Task should be saved with RELAX status");
    }

    @Test
    @DisplayName("Rate-limit auto-switch → user notified via WebSocket")
    void rateLimitShouldNotifyUser() {
        createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        taskProcessor.processTask(TASK_ID);

        verify(notificationManager).notifyProgress(
                eq(TASK_ID), eq("RELAX"), eq(10), anyString());
    }

    @Test
    @DisplayName("Rate-limit auto-switch → NO credits spent or refunded")
    void rateLimitShouldNotSpendOrRefundCredits() {
        createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        taskProcessor.processTask(TASK_ID);

        verify(creditManager, never()).recordUsage(anyString(), anyInt(), anyBoolean());
        verify(creditManager, never()).refundGeneration(anyString(), anyInt(), anyBoolean());
    }

    @Test
    @DisplayName("Rate-limit auto-switch → NO gallery entry saved")
    void rateLimitShouldNotSaveGalleryEntry() {
        createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        taskProcessor.processTask(TASK_ID);

        verify(galleryService, never()).saveGeneration(any(), anyInt());
    }

    @Test
    @DisplayName("Rate-limit auto-switch → NO failure notification (only RELAX progress)")
    void rateLimitShouldNotSendFailureNotification() {
        createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        taskProcessor.processTask(TASK_ID);

        verify(notificationManager, never()).notifyFailure(anyString(), anyString());
        verify(notificationManager, never()).notifyCompletion(anyString(), anyString());
    }

    @Test
    @DisplayName("Non-rate-limit exception → task FAILED (not auto-switched)")
    void nonRateLimitExceptionShouldFailTask() {
        createFastTask();
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
        when(designAgent.processRequest(any()))
                .thenThrow(new RuntimeException("Some other error"));

        DesignState result = taskProcessor.processTask(TASK_ID);

        assertEquals(TaskStatus.FAILED, result.getStatus(),
                "Non-rate-limit exceptions should result in FAILED, not RELAX");
        verify(notificationManager).notifyFailure(eq(TASK_ID), anyString());
    }
}
