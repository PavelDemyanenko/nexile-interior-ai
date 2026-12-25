package com.designgen.api.queue;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.queue.QueueClient;
import com.designgen.infrastructure.queue.QueueClient.ReceivedMessage;
import com.designgen.infrastructure.queue.producer.TaskProducer;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@TestPropertySource(properties = {
        "queue.provider=yandex-mq",
        "queue.producer.enabled=true",
        "queue.consumer.enabled=false"
})
@DisplayName("Queue Integration Tests (LocalStack SQS)")
class QueueIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private TaskProducer taskProducer;

    @Autowired
    private QueueClient queueClient;

    @Autowired
    private SqsClient sqsClient;

    private static final String TEST_USER_ID = "queue-test-user";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, "queue-test@example.com", "queuetest", "USER");
        purgeQueues();
    }

    private void purgeQueues() {
        String designQueueUrl = sqsClient.getQueueUrl(b -> b.queueName("design-queue")).queueUrl();
        String relaxQueueUrl = sqsClient.getQueueUrl(b -> b.queueName("designgen-relax-queue")).queueUrl();
        sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(designQueueUrl).build());
        sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(relaxQueueUrl).build());
    }

    private TaskCreatedEvent buildEvent(String taskId, GenerationMode mode) {
        return TaskCreatedEvent.builder()
                .taskId(taskId)
                .userId(TEST_USER_ID)
                .presetSlug("scandinavian-minimal")
                .customPrompt("modern living room")
                .imagePath("/test/room.jpg")
                .resolution(Resolution.RES_2K)
                .mode(mode)
                .source("TEST")
                .build();
    }

    @Test
    @DisplayName("FAST task → sent to design-queue → received and deleted")
    void fastTaskShouldBeSentAndReceived() {
        TaskCreatedEvent event = buildEvent("task-fast-1", GenerationMode.FAST);

        taskProducer.sendTask(event);

        ReceivedMessage<TaskCreatedEvent> received =
                queueClient.receive("design-queue", TaskCreatedEvent.class);

        assertThat(received).isNotNull();
        assertThat(received.payload().getTaskId()).isEqualTo("task-fast-1");
        assertThat(received.payload().getMode()).isEqualTo(GenerationMode.FAST);
        assertThat(received.payload().getUserId()).isEqualTo(TEST_USER_ID);

        queueClient.delete("design-queue", received.receiptHandle());

        ReceivedMessage<TaskCreatedEvent> secondReceive =
                queueClient.receive("design-queue", TaskCreatedEvent.class);
        assertThat(secondReceive).isNull();
    }

    @Test
    @DisplayName("RELAX task → sent to designgen-relax-queue → received and deleted")
    void relaxTaskShouldBeSentToRelaxQueue() {
        TaskCreatedEvent event = buildEvent("task-relax-1", GenerationMode.RELAX);

        taskProducer.sendTask(event);

        ReceivedMessage<TaskCreatedEvent> received =
                queueClient.receive("designgen-relax-queue", TaskCreatedEvent.class);

        assertThat(received).isNotNull();
        assertThat(received.payload().getTaskId()).isEqualTo("task-relax-1");
        assertThat(received.payload().getMode()).isEqualTo(GenerationMode.RELAX);

        queueClient.delete("designgen-relax-queue", received.receiptHandle());
    }

    @Test
    @DisplayName("FAST task should NOT appear in relax queue")
    void fastTaskShouldNotAppearInRelaxQueue() {
        TaskCreatedEvent event = buildEvent("task-fast-2", GenerationMode.FAST);

        taskProducer.sendTask(event);

        ReceivedMessage<TaskCreatedEvent> relaxReceive =
                queueClient.receive("designgen-relax-queue", TaskCreatedEvent.class);

        assertThat(relaxReceive).isNull();
    }

    @Test
    @DisplayName("RELAX task should NOT appear in design-queue")
    void relaxTaskShouldNotAppearInMainQueue() {
        TaskCreatedEvent event = buildEvent("task-relax-2", GenerationMode.RELAX);

        taskProducer.sendTask(event);

        ReceivedMessage<TaskCreatedEvent> mainReceive =
                queueClient.receive("design-queue", TaskCreatedEvent.class);

        assertThat(mainReceive).isNull();
    }

    @Test
    @DisplayName("receiveBatch should return multiple messages")
    void receiveBatchShouldReturnMultipleMessages() {
        for (int i = 0; i < 3; i++) {
            taskProducer.sendTask(buildEvent("task-batch-" + i, GenerationMode.FAST));
        }

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            var messages = queueClient.receiveBatch("design-queue", TaskCreatedEvent.class, 10);
            assertThat(messages).hasSize(3);
            assertThat(messages).extracting(m -> m.payload().getTaskId())
                    .containsExactlyInAnyOrder("task-batch-0", "task-batch-1", "task-batch-2");
        });
    }

    @Test
    @DisplayName("sendWithDelay should deliver message after delay")
    void sendWithDelayShouldDeliverAfterDelay() {
        TaskCreatedEvent event = buildEvent("task-delayed-1", GenerationMode.FAST);

        queueClient.sendWithDelay("design-queue", event, 0);

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            ReceivedMessage<TaskCreatedEvent> received =
                    queueClient.receive("design-queue", TaskCreatedEvent.class);
            assertThat(received).isNotNull();
            assertThat(received.payload().getTaskId()).isEqualTo("task-delayed-1");
        });
    }

    @Test
    @DisplayName("Full cycle: send → receive → delete → verify queue empty")
    void fullCycleSendReceiveDelete() {
        TaskCreatedEvent event = buildEvent("task-cycle-1", GenerationMode.FAST);

        queueClient.send("design-queue", event);

        ReceivedMessage<TaskCreatedEvent> received =
                queueClient.receive("design-queue", TaskCreatedEvent.class);
        assertThat(received).isNotNull();

        queueClient.delete("design-queue", received.receiptHandle());

        await().atMost(Duration.ofSeconds(25)).untilAsserted(() -> {
            ReceivedMessage<TaskCreatedEvent> r =
                    queueClient.receive("design-queue", TaskCreatedEvent.class);
            assertThat(r).isNull();
        });
    }

    @Test
    @DisplayName("Mixed FAST and RELAX tasks route to correct queues")
    void mixedTasksRouteToCorrectQueues() {
        taskProducer.sendTask(buildEvent("mixed-fast", GenerationMode.FAST));
        taskProducer.sendTask(buildEvent("mixed-relax", GenerationMode.RELAX));

        ReceivedMessage<TaskCreatedEvent> fastReceived =
                queueClient.receive("design-queue", TaskCreatedEvent.class);
        assertThat(fastReceived).isNotNull();
        assertThat(fastReceived.payload().getTaskId()).isEqualTo("mixed-fast");

        ReceivedMessage<TaskCreatedEvent> relaxReceived =
                queueClient.receive("designgen-relax-queue", TaskCreatedEvent.class);
        assertThat(relaxReceived).isNotNull();
        assertThat(relaxReceived.payload().getTaskId()).isEqualTo("mixed-relax");
    }
}
