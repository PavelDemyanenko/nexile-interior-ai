package com.designgen.application.queue;

import java.util.List;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.GenerationMode;
import com.designgen.infrastructure.queue.QueueClient;
import com.designgen.infrastructure.queue.QueueClient.ReceivedMessage;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("SqsTaskConsumer unit tests")
class SqsTaskConsumerTest {

    @Mock
    private QueueClient queueClient;
    @Mock
    private TaskHandler taskHandler;
    @Mock
    private BatchAggregator batchAggregator;

    private SqsTaskConsumer consumer;

    @BeforeEach
    void setUp() {
        Executor directExecutor = Runnable::run;
        consumer = new SqsTaskConsumer(queueClient, taskHandler, batchAggregator, directExecutor);
        ReflectionTestUtils.setField(consumer, "queueName", "design.queue");
        ReflectionTestUtils.setField(consumer, "batchSize", 10);
    }

    private TaskCreatedEvent buildEvent(String taskId) {
        return TaskCreatedEvent.builder()
                .taskId(taskId)
                .userId("user-1")
                .mode(GenerationMode.FAST)
                .build();
    }

    @Test
    @DisplayName("empty queue → flush pending and return")
    void emptyQueueShouldFlushPending() {
        when(queueClient.receiveBatch(eq("design.queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(List.of());

        consumer.pollQueue();

        verify(batchAggregator).flushPending();
        verify(taskHandler, never()).handleTask(any());
    }

    @Test
    @DisplayName("messages → handle each task and delete from queue")
    void messagesShouldBeHandledAndDeleted() {
        TaskCreatedEvent event1 = buildEvent("t1");
        TaskCreatedEvent event2 = buildEvent("t2");
        List<ReceivedMessage<TaskCreatedEvent>> messages = List.of(
                new ReceivedMessage<>(event1, "handle-1"),
                new ReceivedMessage<>(event2, "handle-2"));

        when(queueClient.receiveBatch(eq("design.queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(messages);

        consumer.pollQueue();

        verify(taskHandler).handleTask(event1);
        verify(taskHandler).handleTask(event2);
        verify(queueClient).delete("design.queue", "handle-1");
        verify(queueClient).delete("design.queue", "handle-2");
        verify(batchAggregator, never()).flushPending();
    }

    @Test
    @DisplayName("task handler exception → message not deleted (returns to queue)")
    void taskHandlerExceptionShouldNotDeleteMessage() {
        TaskCreatedEvent event = buildEvent("t1");
        List<ReceivedMessage<TaskCreatedEvent>> messages = List.of(
                new ReceivedMessage<>(event, "handle-1"));

        when(queueClient.receiveBatch(eq("design.queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(messages);
        org.mockito.Mockito.doThrow(new RuntimeException("Processing failed"))
                .when(taskHandler).handleTask(event);

        consumer.pollQueue();

        verify(queueClient, never()).delete(eq("design.queue"), any());
    }

    @Test
    @DisplayName("queueClient receiveBatch exception → should not propagate")
    void queueClientExceptionShouldNotPropagate() {
        when(queueClient.receiveBatch(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenThrow(new RuntimeException("SQS error"));

        consumer.pollQueue();
    }
}
