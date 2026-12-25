package com.designgen.application.service;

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
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.RedisProgressNotifier;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("TaskProcessor unit tests (creditsSpent + batchQueued from DesignState)")
class TaskProcessorTest {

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

    private static final String TASK_ID = "task-1";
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

    private DesignTask createTask(GenerationMode mode) {
        DesignTask task = DesignTask.builder()
                .taskId(TASK_ID)
                .userId(USER_ID)
                .imagePath("/test/room.jpg")
                .resolution(Resolution.RES_1K)
                .mode(mode)
                .status(TaskStatus.PENDING)
                .build();
        when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));
        return task;
    }

    private void mockQuota(GenerationMode effectiveMode) {
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(effectiveMode, false));
    }

    @Test
    @DisplayName("Fast mode: creditsSpent from DesignState → recordUsage called")
    void fastModeShouldRecordUsageFromState() {
        createTask(GenerationMode.FAST);
        mockQuota(GenerationMode.FAST);

        DesignState result = DesignState.initial(TASK_ID, USER_ID, "/test/room.jpg");
        result.setStatus(TaskStatus.COMPLETED);
        result.setFinalImagePath("generated/result.png");
        result.setCreditsSpent(3);
        result.setBatchQueued(false);
        when(designAgent.processRequest(any())).thenReturn(result);

        taskProcessor.processTask(TASK_ID);

        verify(creditManager).recordUsage(USER_ID, 3, true);
        verify(galleryService).saveGeneration(any(), eq(3));
    }

    @Test
    @DisplayName("RELAX batch-queued: batchQueued=true from DesignState → task set to RELAX, no recordUsage")
    void relaxBatchQueuedShouldSetRelaxAndSkipRecordUsage() {
        createTask(GenerationMode.RELAX);
        mockQuota(GenerationMode.RELAX);

        DesignState result = DesignState.initial(TASK_ID, USER_ID, "/test/room.jpg");
        result.setStatus(TaskStatus.COMPLETED);
        result.setBatchQueued(true);
        result.setCreditsSpent(0);
        when(designAgent.processRequest(any())).thenReturn(result);

        taskProcessor.processTask(TASK_ID);

        verify(notificationManager).notifyProgress(eq(TASK_ID), eq("RELAX"), eq(50), anyString());
        verify(creditManager, never()).recordUsage(anyString(), anyInt(), anyBoolean());
        verify(galleryService, never()).saveGeneration(any(), anyInt());
    }

    @Test
    @DisplayName("Fast mode failure: creditsSpent from DesignState → refundGeneration called")
    void fastModeFailureShouldRefundFromState() {
        createTask(GenerationMode.FAST);
        mockQuota(GenerationMode.FAST);

        DesignState result = DesignState.initial(TASK_ID, USER_ID, "/test/room.jpg");
        result.setStatus(TaskStatus.FAILED);
        result.setError("Generation failed");
        result.setCreditsSpent(3);
        result.setBatchQueued(false);
        when(designAgent.processRequest(any())).thenReturn(result);

        taskProcessor.processTask(TASK_ID);

        verify(creditManager).refundGeneration(USER_ID, 3, true);
        verify(creditManager, never()).recordUsage(anyString(), anyInt(), anyBoolean());
        verify(notificationManager).notifyFailure(eq(TASK_ID), anyString());
        verify(galleryService, never()).saveGeneration(any(), anyInt());
    }

    @Test
    @DisplayName("Matched products are persisted to the task row, not just cached in Redis")
    void matchedProductsPersistedToTask() {
        DesignTask task = createTask(GenerationMode.FAST);
        mockQuota(GenerationMode.FAST);

        DesignState result = DesignState.initial(TASK_ID, USER_ID, "/test/room.jpg");
        result.setStatus(TaskStatus.COMPLETED);
        result.setFinalImagePath("generated/result.png");
        result.setCreditsSpent(3);
        result.setBatchQueued(false);
        result.setProducts(java.util.List.of(java.util.Map.of("productId", "sofa-1", "name", "Sofa")));
        when(designAgent.processRequest(any())).thenReturn(result);

        taskProcessor.processTask(TASK_ID);

        verify(redisProgressNotifier).saveProducts(eq(TASK_ID), eq(result.getProducts()));
        org.assertj.core.api.Assertions.assertThat(task.getProductsJson()).contains("sofa-1");
    }
}
