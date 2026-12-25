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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("RelaxTaskConsumer unit tests")
class RelaxTaskConsumerTest {

    @Mock
    private QueueClient queueClient;
    @Mock
    private TaskHandler taskHandler;
    @Mock
    private BatchAggregator batchAggregator;

    private RelaxTaskConsumer consumer;

    @BeforeEach
    void setUp() {
        Executor directExecutor = Runnable::run;
        consumer = new RelaxTaskConsumer(queueClient, taskHandler, batchAggregator, directExecutor);
        ReflectionTestUtils.setField(consumer, "relaxQueueName", "designgen-relax-queue");
        ReflectionTestUtils.setField(consumer, "batchSize", 10);
    }

    private TaskCreatedEvent buildEvent(String taskId) {
        return TaskCreatedEvent.builder()
                .taskId(taskId)
                .userId("user-1")
                .mode(GenerationMode.RELAX)
                .build();
    }

    @Test
    @DisplayName("empty queue → flush pending and return")
    void emptyQueueShouldFlushPending() {
        when(queueClient.receiveBatch(eq("designgen-relax-queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(List.of());

        consumer.pollRelaxQueue();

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

        when(queueClient.receiveBatch(eq("designgen-relax-queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(messages);

        consumer.pollRelaxQueue();

        verify(taskHandler).handleTask(event1);
        verify(taskHandler).handleTask(event2);
        verify(queueClient).delete("designgen-relax-queue", "handle-1");
        verify(queueClient).delete("designgen-relax-queue", "handle-2");
        verify(batchAggregator, never()).flushPending();
    }

    @Test
    @DisplayName("task handler exception → message not deleted (returns to queue)")
    void taskHandlerExceptionShouldNotDeleteMessage() {
        TaskCreatedEvent event = buildEvent("t1");
        List<ReceivedMessage<TaskCreatedEvent>> messages = List.of(
                new ReceivedMessage<>(event, "handle-1"));

        when(queueClient.receiveBatch(eq("designgen-relax-queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(messages);
        org.mockito.Mockito.doThrow(new RuntimeException("Processing failed"))
                .when(taskHandler).handleTask(event);

        consumer.pollRelaxQueue();

        verify(queueClient, never()).delete(eq("designgen-relax-queue"), any());
    }

    @Test
    @DisplayName("queueClient receiveBatch exception → should not propagate")
    void queueClientExceptionShouldNotPropagate() {
        when(queueClient.receiveBatch(any(), any(), anyInt()))
                .thenThrow(new RuntimeException("SQS error"));

        consumer.pollRelaxQueue();
    }

    @Test
    @DisplayName("multiple messages processed concurrently — all complete before join")
    void multipleMessagesShouldAllCompleteBeforeJoin() {
        TaskCreatedEvent event1 = buildEvent("t1");
        TaskCreatedEvent event2 = buildEvent("t2");
        TaskCreatedEvent event3 = buildEvent("t3");
        List<ReceivedMessage<TaskCreatedEvent>> messages = List.of(
                new ReceivedMessage<>(event1, "h1"),
                new ReceivedMessage<>(event2, "h2"),
                new ReceivedMessage<>(event3, "h3"));

        when(queueClient.receiveBatch(eq("designgen-relax-queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(messages);

        consumer.pollRelaxQueue();

        verify(taskHandler).handleTask(event1);
        verify(taskHandler).handleTask(event2);
        verify(taskHandler).handleTask(event3);
        verify(queueClient).delete("designgen-relax-queue", "h1");
        verify(queueClient).delete("designgen-relax-queue", "h2");
        verify(queueClient).delete("designgen-relax-queue", "h3");
    }

    @Test
    @DisplayName("mixed success and failure → only successful tasks deleted")
    void mixedSuccessAndFailureShouldDeleteOnlySuccessful() {
        TaskCreatedEvent okEvent = buildEvent("ok");
        TaskCreatedEvent failEvent = buildEvent("fail");
        List<ReceivedMessage<TaskCreatedEvent>> messages = List.of(
                new ReceivedMessage<>(okEvent, "handle-ok"),
                new ReceivedMessage<>(failEvent, "handle-fail"));

        when(queueClient.receiveBatch(eq("designgen-relax-queue"), eq(TaskCreatedEvent.class), eq(10)))
                .thenReturn(messages);
        org.mockito.Mockito.doThrow(new RuntimeException("fail"))
                .when(taskHandler).handleTask(failEvent);

        consumer.pollRelaxQueue();

        verify(queueClient).delete("designgen-relax-queue", "handle-ok");
        verify(queueClient, never()).delete("designgen-relax-queue", "handle-fail");
    }
}
