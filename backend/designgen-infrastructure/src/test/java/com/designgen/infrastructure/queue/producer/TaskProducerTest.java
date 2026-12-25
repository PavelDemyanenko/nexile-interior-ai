package com.designgen.infrastructure.queue.producer;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.queue.QueueClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("TaskProducer unit tests")
class TaskProducerTest {

    @Mock
    private QueueClient queueClient;

    private TaskProducer taskProducer;

    @BeforeEach
    void setUp() {
        taskProducer = new TaskProducer(queueClient);
        ReflectionTestUtils.setField(taskProducer, "queueName", "design.queue");
        ReflectionTestUtils.setField(taskProducer, "relaxQueueName", "designgen-relax-queue");
    }

    private TaskCreatedEvent buildEvent(GenerationMode mode) {
        return TaskCreatedEvent.builder()
                .taskId("task-123")
                .userId("user-1")
                .mode(mode)
                .resolution(Resolution.RES_1K)
                .build();
    }

    @Test
    @DisplayName("FAST mode → sends to main queue")
    void shouldSendToMainQueueForFastMode() {
        TaskCreatedEvent event = buildEvent(GenerationMode.FAST);

        taskProducer.sendTask(event);

        verify(queueClient).send("design.queue", event);
    }

    @Test
    @DisplayName("RELAX mode → sends to relax queue")
    void shouldSendToRelaxQueueForRelaxMode() {
        TaskCreatedEvent event = buildEvent(GenerationMode.RELAX);

        taskProducer.sendTask(event);

        verify(queueClient).send("designgen-relax-queue", event);
    }

    @Test
    @DisplayName("Should send exactly once")
    void shouldSendExactlyOnce() {
        TaskCreatedEvent event = buildEvent(GenerationMode.FAST);

        taskProducer.sendTask(event);

        verify(queueClient, times(1)).send(any(String.class), any());
    }

    @Test
    @DisplayName("Multiple sends should route to correct queues")
    void multipleSendsShouldRouteCorrectly() {
        TaskCreatedEvent fastEvent = buildEvent(GenerationMode.FAST);
        TaskCreatedEvent relaxEvent = buildEvent(GenerationMode.RELAX);

        taskProducer.sendTask(fastEvent);
        taskProducer.sendTask(relaxEvent);

        ArgumentCaptor<String> queueCaptor = ArgumentCaptor.forClass(String.class);
        verify(queueClient, times(2)).send(queueCaptor.capture(), any());

        List<String> queues = queueCaptor.getAllValues();
        assertThat(queues).containsExactly("design.queue", "designgen-relax-queue");
    }

    @Test
    @DisplayName("Null mode → sends to main queue (not relax)")
    void shouldSendToMainQueueForNullMode() {
        TaskCreatedEvent event = TaskCreatedEvent.builder()
                .taskId("task-123")
                .userId("user-1")
                .mode(null)
                .build();

        taskProducer.sendTask(event);

        verify(queueClient).send("design.queue", event);
    }

    @Test
    @DisplayName("Custom queue names should be respected")
    void shouldRespectCustomQueueNames() {
        ReflectionTestUtils.setField(taskProducer, "queueName", "custom-fast");
        ReflectionTestUtils.setField(taskProducer, "relaxQueueName", "custom-relax");

        taskProducer.sendTask(buildEvent(GenerationMode.FAST));
        taskProducer.sendTask(buildEvent(GenerationMode.RELAX));

        verify(queueClient).send(eq("custom-fast"), any());
        verify(queueClient).send(eq("custom-relax"), any());
    }
}
