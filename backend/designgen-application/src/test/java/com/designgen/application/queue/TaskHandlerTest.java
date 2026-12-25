package com.designgen.application.queue;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.designgen.application.service.DesignGeneratorService;
import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.TaskRepository;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("TaskHandler unit tests")
class TaskHandlerTest {

    @Mock
    private DesignGeneratorService designGeneratorService;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private TaskHandler taskHandler;

    @org.junit.jupiter.api.BeforeEach
    void setUpRedis() {
        org.mockito.Mockito.lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    private TaskCreatedEvent buildEvent() {
        return TaskCreatedEvent.builder()
                .taskId("task-123")
                .userId("user-1")
                .build();
    }

    private DesignTask buildTask(TaskStatus status) {
        DesignTask task = new DesignTask();
        task.setTaskId("task-123");
        task.setStatus(status);
        return task;
    }

    @Test
    @DisplayName("Should process task successfully when PENDING and lock acquired")
    void shouldProcessTaskSuccessfully() {
        TaskCreatedEvent event = buildEvent();
        when(taskRepository.findByTaskId("task-123")).thenReturn(Optional.empty());
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        taskHandler.handleTask(event);

        verify(designGeneratorService).processTask("task-123");
    }

    @Test
    @DisplayName("Should swallow exception from DesignGeneratorService")
    void shouldSwallowExceptionFromDesignGeneratorService() {
        TaskCreatedEvent event = buildEvent();
        when(taskRepository.findByTaskId("task-123")).thenReturn(Optional.empty());
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        doThrow(new RuntimeException("Processing failed"))
                .when(designGeneratorService).processTask("task-123");

        taskHandler.handleTask(event);

        verify(designGeneratorService).processTask("task-123");
    }

    @Test
    @DisplayName("Should skip duplicate when task already COMPLETED")
    void shouldSkipDuplicateCompleted() {
        TaskCreatedEvent event = buildEvent();
        when(taskRepository.findByTaskId("task-123")).thenReturn(Optional.of(buildTask(TaskStatus.COMPLETED)));

        taskHandler.handleTask(event);

        verify(designGeneratorService, never()).processTask(anyString());
    }

    @Test
    @DisplayName("Should skip duplicate when task already PROCESSING")
    void shouldSkipDuplicateProcessing() {
        TaskCreatedEvent event = buildEvent();
        when(taskRepository.findByTaskId("task-123")).thenReturn(Optional.of(buildTask(TaskStatus.PROCESSING)));

        taskHandler.handleTask(event);

        verify(designGeneratorService, never()).processTask(anyString());
    }

    @Test
    @DisplayName("Should skip duplicate when task already FAILED")
    void shouldSkipDuplicateFailed() {
        TaskCreatedEvent event = buildEvent();
        when(taskRepository.findByTaskId("task-123")).thenReturn(Optional.of(buildTask(TaskStatus.FAILED)));

        taskHandler.handleTask(event);

        verify(designGeneratorService, never()).processTask(anyString());
    }

    @Test
    @DisplayName("Should skip when lock already held by another worker")
    void shouldSkipWhenLockHeld() {
        TaskCreatedEvent event = buildEvent();
        when(taskRepository.findByTaskId("task-123")).thenReturn(Optional.empty());
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        taskHandler.handleTask(event);

        verify(designGeneratorService, never()).processTask(anyString());
    }
}
