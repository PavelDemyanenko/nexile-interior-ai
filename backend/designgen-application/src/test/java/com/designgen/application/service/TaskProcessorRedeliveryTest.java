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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

@ExtendWith(MockitoExtension.class)
@DisplayName("TaskProcessor: redelivered queue messages")
class TaskProcessorRedeliveryTest {

    @Mock private DesignAgent designAgent;
    @Mock private TaskRepository taskRepository;
    @Mock private GalleryService galleryService;
    @Mock private PresetService presetService;
    @Mock private QuotaValidator quotaValidator;
    @Mock private CreditManager creditManager;
    @Mock private NotificationManager notificationManager;
    @Mock private RedisProgressNotifier redisProgressNotifier;
    @Mock private ImageGenerationTool imageGenerationTool;

    private static final String TASK_ID = "task-redelivered";

    @Test
    @DisplayName("a task that is already FAILED or COMPLETED is skipped: no second generation, no second charge")
    void terminalTaskIsSkipped() {
        TaskProcessor processor = new TaskProcessor(
                designAgent, taskRepository, galleryService, presetService, quotaValidator, creditManager,
                notificationManager, redisProgressNotifier, new com.fasterxml.jackson.databind.ObjectMapper(),
                imageGenerationTool, org.mockito.Mockito.mock(PrepaidTaskSettlement.class));

        for (TaskStatus terminal : new TaskStatus[] {TaskStatus.FAILED, TaskStatus.COMPLETED}) {
            DesignTask task = DesignTask.builder().taskId(TASK_ID).userId("u1").imagePath("/x.jpg")
                    .resolution(Resolution.RES_1K).mode(GenerationMode.FAST).status(terminal).build();
            when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));

            DesignState state = processor.processTask(TASK_ID);

            assertThat(state.getStatus()).isEqualTo(terminal);
        }
        verify(designAgent, never()).processRequest(any());
        verify(creditManager, never()).recordUsage(anyString(), anyInt(), anyBoolean());
    }
}
