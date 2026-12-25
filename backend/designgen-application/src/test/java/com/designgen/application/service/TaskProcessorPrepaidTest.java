package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.application.agent.DesignAgent;
import com.designgen.application.graph.DesignState;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

/** TEMPORARY mode: a manual generation fulfilled by the AI pipeline is settled at submission, the pipeline charges nothing. */
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskProcessor: prepaid (manual-by-AI) tasks")
class TaskProcessorPrepaidTest {

    @Mock private DesignAgent designAgent;
    @Mock private TaskRepository taskRepository;
    @Mock private GalleryService galleryService;
    @Mock private PresetService presetService;
    @Mock private QuotaValidator quotaValidator;
    @Mock private CreditManager creditManager;
    @Mock private NotificationManager notificationManager;
    @Mock private RedisProgressNotifier redisProgressNotifier;
    @Mock private ImageGenerationTool imageGenerationTool;
    @Mock private PrepaidTaskSettlement prepaidSettlement;

    private TaskProcessor taskProcessor;

    private static final String TASK_ID = "task-1";
    private static final String USER_ID = "user-1";

    @BeforeEach
    void setUp() {
        taskProcessor = new TaskProcessor(
                designAgent, taskRepository, galleryService, presetService,
                quotaValidator, creditManager, notificationManager, redisProgressNotifier,
                new com.fasterxml.jackson.databind.ObjectMapper(), imageGenerationTool, prepaidSettlement);
    }

    private void prepaidTask() {
        DesignTask task = DesignTask.builder()
                .taskId(TASK_ID).userId(USER_ID).imagePath("/test/room.jpg")
                .resolution(Resolution.RES_1K).mode(GenerationMode.FAST).status(TaskStatus.PENDING).build();
        task.addMetadata(PrepaidTaskSettlement.PREPAID_KEY, "true");
        when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));
        when(quotaValidator.resolveEffectiveMode(any(), any()))
                .thenReturn(new QuotaValidator.QuotaResult(GenerationMode.FAST, false));
    }

    @Test
    @DisplayName("the balance is not checked and the agent gets prepaid=true; nothing is recorded or charged")
    void prepaidSkipsTheBalanceCheckAndTheCharge() {
        prepaidTask();
        DesignState result = DesignState.initial(TASK_ID, USER_ID, "/test/room.jpg");
        result.setStatus(TaskStatus.COMPLETED);
        result.setFinalImagePath("generated/result.png");
        result.setCreditsSpent(0);
        when(designAgent.processRequest(any())).thenReturn(result);

        taskProcessor.processTask(TASK_ID);

        verify(imageGenerationTool, never()).calculateExpectedCost(any(), any(), any());
        verify(creditManager, never()).hasEnoughCredits(anyString(), anyInt());
        verify(creditManager, never()).recordUsage(anyString(), anyInt(), anyBoolean());
        ArgumentCaptor<DesignState> state = ArgumentCaptor.forClass(DesignState.class);
        verify(designAgent).processRequest(state.capture());
        assertThat(state.getValue().getData().get("prepaid")).isEqualTo(true);
    }

    @Test
    @DisplayName("a failed prepaid task is settled (refund or restored free right), not refunded through the usage counters")
    void failedPrepaidTaskIsSettled() {
        prepaidTask();
        when(designAgent.processRequest(any())).thenThrow(new IllegalStateException("provider down"));

        taskProcessor.processTask(TASK_ID);

        verify(prepaidSettlement).settleFailure(any(DesignTask.class));
        verify(creditManager, never()).refundGeneration(anyString(), anyInt(), anyBoolean());
    }

    @Test
    @DisplayName("a result that comes back FAILED settles the prepaid task too")
    void failedResultIsSettled() {
        prepaidTask();
        DesignState result = DesignState.initial(TASK_ID, USER_ID, "/test/room.jpg");
        result.setStatus(TaskStatus.FAILED);
        result.setError("no image");
        when(designAgent.processRequest(any())).thenReturn(result);

        taskProcessor.processTask(TASK_ID);

        verify(prepaidSettlement).settleFailure(any(DesignTask.class));
    }
}
