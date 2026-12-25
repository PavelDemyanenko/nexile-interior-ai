package com.designgen.application.queue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.application.ai.AiGateway;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("BatchAggregator unit tests")
class BatchAggregatorTest {

    @Mock
    private AiGateway aiGateway;
    @Mock
    private TaskRepository taskRepository;

    private BatchAggregator aggregator;

    @BeforeEach
    void setUp() {
        aggregator = new BatchAggregator(aiGateway, taskRepository);
        ReflectionTestUtils.setField(aggregator, "imageModel", "gemini-2.5-flash-image");
        ReflectionTestUtils.setField(aggregator, "maxRequests", 50);
        ReflectionTestUtils.setField(aggregator, "webhookUrl", "");
        ReflectionTestUtils.setField(aggregator, "webhookSecret", "");
        ReflectionTestUtils.setField(aggregator, "imageTemperature", 0.9f);
    }

    @Test
    @DisplayName("flush with no pending requests → no-op")
    void flushWithNoPendingShouldDoNothing() {
        aggregator.flush();

        verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("flushPending with no pending → no-op")
    void flushPendingWithNoPendingShouldDoNothing() {
        aggregator.flushPending();

        verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("submit + flush with AiGateway throwing → mark tasks as FAILED")
    void flushWithGatewayThrowingShouldMarkTasksFailed() {
        DesignTask task = DesignTask.builder().taskId("task-1").userId("user-1").build();
        when(taskRepository.findByTaskId("task-1")).thenReturn(Optional.of(task));
        when(aiGateway.submitBatch(any())).thenThrow(new RuntimeException("Gateway not available"));

        aggregator.submit("task-1", "user-1", "prompt", Resolution.RES_1K, GenerationMode.RELAX);
        aggregator.flush();

        verify(taskRepository, times(2)).save(any(DesignTask.class));
    }

    @Test
    @DisplayName("flushPending after submit → should flush")
    void flushPendingAfterSubmitShouldFlush() {
        DesignTask task = DesignTask.builder().taskId("task-1").userId("user-1").build();
        when(taskRepository.findByTaskId("task-1")).thenReturn(Optional.of(task));
        when(aiGateway.submitBatch(any())).thenThrow(new RuntimeException("Gateway not available"));

        aggregator.submit("task-1", "user-1", "prompt", Resolution.RES_1K, GenerationMode.RELAX);
        aggregator.flushPending();

        verify(taskRepository, times(2)).save(any(DesignTask.class));
    }

    @Test
    @DisplayName("submit reaching maxRequests → auto-flush")
    void submitReachingMaxRequestsShouldAutoFlush() {
        ReflectionTestUtils.setField(aggregator, "maxRequests", 2);
        DesignTask task1 = DesignTask.builder().taskId("task-1").userId("user-1").build();
        DesignTask task2 = DesignTask.builder().taskId("task-2").userId("user-2").build();
        when(taskRepository.findByTaskId("task-1")).thenReturn(Optional.of(task1));
        when(taskRepository.findByTaskId("task-2")).thenReturn(Optional.of(task2));
        when(aiGateway.submitBatch(any())).thenThrow(new RuntimeException("Gateway not available"));

        aggregator.submit("task-1", "user-1", "prompt1", Resolution.RES_1K, GenerationMode.RELAX);
        aggregator.submit("task-2", "user-2", "prompt2", Resolution.RES_1K, GenerationMode.RELAX);

        verify(taskRepository, times(4)).save(any(DesignTask.class));
    }

    @Test
    @DisplayName("recoverPendingOnStartup → orphan RELAX tasks with batchPrompt re-queued, without batchPrompt marked FAILED")
    void recoverPendingOnStartupShouldRequeueOrphansAndFailUnrecoverable() {
        DesignTask orphanWithPrompt = DesignTask.builder().taskId("orphan-1").userId("user-1").build();
        orphanWithPrompt.setStatus(TaskStatus.RELAX);
        orphanWithPrompt.addMetadata("batchPrompt", "generate interior");
        orphanWithPrompt.setResolution(Resolution.RES_1K);
        orphanWithPrompt.setMode(GenerationMode.RELAX);

        DesignTask withBatchJob = DesignTask.builder().taskId("batch-1").userId("user-2").build();
        withBatchJob.setStatus(TaskStatus.RELAX);
        withBatchJob.addMetadata("batchJobName", "job-123");

        DesignTask orphanNoPrompt = DesignTask.builder().taskId("orphan-2").userId("user-3").build();
        orphanNoPrompt.setStatus(TaskStatus.RELAX);

        when(taskRepository.findByStatusAndMode(TaskStatus.RELAX, GenerationMode.RELAX))
                .thenReturn(List.of(orphanWithPrompt, withBatchJob, orphanNoPrompt));

        aggregator.recoverPendingOnStartup();

        verify(taskRepository, never()).save(orphanWithPrompt);
        verify(taskRepository, never()).save(withBatchJob);
        verify(taskRepository).save(orphanNoPrompt);
    }

    @Test
    @DisplayName("recoverPendingOnStartup with no orphans → no saves")
    void recoverPendingOnStartupWithNoOrphansShouldNotSave() {
        when(taskRepository.findByStatusAndMode(TaskStatus.RELAX, GenerationMode.RELAX))
                .thenReturn(List.of());

        aggregator.recoverPendingOnStartup();

        verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("flush with task not found in repo → should not throw")
    void flushWithTaskNotFoundShouldNotThrow() {
        when(taskRepository.findByTaskId("missing")).thenReturn(Optional.empty());
        when(aiGateway.submitBatch(any())).thenThrow(new RuntimeException("Gateway not available"));

        aggregator.submit("missing", "user-1", "prompt", Resolution.RES_1K, GenerationMode.RELAX);
        aggregator.flush();
    }

    @Test
    @DisplayName("flush with successful gateway submission → saves batchJobName metadata")
    void flushWithSuccessfulGatewayShouldSaveJobName() {
        DesignTask task = DesignTask.builder().taskId("task-1").userId("user-1").build();
        when(taskRepository.findByTaskId("task-1")).thenReturn(Optional.of(task));
        when(aiGateway.submitBatch(any()))
                .thenReturn(new AiGateway.BatchJobResult("batch-jobs/test-001"));

        aggregator.submit("task-1", "user-1", "prompt", Resolution.RES_1K, GenerationMode.RELAX);
        aggregator.flush();

        verify(taskRepository, times(2)).save(any(DesignTask.class));
    }
}
