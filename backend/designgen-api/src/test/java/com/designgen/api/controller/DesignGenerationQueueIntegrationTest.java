package com.designgen.api.controller;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.domain.event.TaskCreatedEvent;
import com.designgen.domain.model.GenerationMode;
import com.designgen.infrastructure.queue.QueueClient;
import com.designgen.infrastructure.queue.QueueClient.ReceivedMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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
@DisplayName("Design Generation Async Queue Integration Tests")
class DesignGenerationQueueIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private QueueClient queueClient;

    @Autowired
    private SqsClient sqsClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@designgen.local";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "asynctest", "USER", "ADMIN", "PREMIUM");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "START", 100, 0, 0);
        purgeQueues();
    }

    private void purgeQueues() {
        String designQueueUrl = sqsClient.getQueueUrl(b -> b.queueName("design-queue")).queueUrl();
        String relaxQueueUrl = sqsClient.getQueueUrl(b -> b.queueName("designgen-relax-queue")).queueUrl();
        sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(designQueueUrl).build());
        sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(relaxQueueUrl).build());
    }

    private MvcTestResult postGenerate(String json) {
        return mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private String extractField(MvcTestResult result, String field) {
        try {
            JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
            return node.get(field).asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract field " + field, e);
        }
    }

    @Test
    @DisplayName("Fast mode → 202 Accepted, task PENDING in DB, message in design-queue")
    void fastModeShouldQueueTaskAndReturn202() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "presetSlug": "scandinavian-minimal",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        MvcTestResult result = postGenerate(json);
        assertThat(result).hasStatus(HttpStatus.ACCEPTED);

        String taskId = extractField(result, "taskId");
        assertThat(taskId).isNotNull();
        assertThat(extractField(result, "status")).isEqualTo("PENDING");
        assertThat(getTaskStatus(taskId)).isEqualTo("PENDING");

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            ReceivedMessage<TaskCreatedEvent> msg =
                    queueClient.receive("design-queue", TaskCreatedEvent.class);
            assertThat(msg).isNotNull();
            assertThat(msg.payload().getTaskId()).isEqualTo(taskId);
            assertThat(msg.payload().getMode()).isEqualTo(GenerationMode.FAST);
        });
    }

    @Test
    @DisplayName("Relax mode → 202 Accepted, message in designgen-relax-queue")
    void relaxModeShouldQueueToRelaxQueue() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "presetSlug": "scandinavian-minimal",
                    "resolution": "2K",
                    "mode": "Relax"
                }""";

        MvcTestResult result = postGenerate(json);
        assertThat(result).hasStatus(HttpStatus.ACCEPTED);

        String taskId = extractField(result, "taskId");
        assertThat(getTaskStatus(taskId)).isEqualTo("PENDING");

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            ReceivedMessage<TaskCreatedEvent> msg =
                    queueClient.receive("designgen-relax-queue", TaskCreatedEvent.class);
            assertThat(msg).isNotNull();
            assertThat(msg.payload().getTaskId()).isEqualTo(taskId);
            assertThat(msg.payload().getMode()).isEqualTo(GenerationMode.RELAX);
        });

        ReceivedMessage<TaskCreatedEvent> mainQueueMsg =
                queueClient.receive("design-queue", TaskCreatedEvent.class);
        assertThat(mainQueueMsg).isNull();
    }

    @Test
    @DisplayName("Queued task should not be processed synchronously (stays PENDING)")
    void queuedTaskShouldRemainPending() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        MvcTestResult result = postGenerate(json);
        assertThat(result).hasStatus(HttpStatus.ACCEPTED);

        String taskId = extractField(result, "taskId");
        assertThat(getTaskStatus(taskId)).isEqualTo("PENDING");
        assertThat(getTaskCountForUser(TEST_USER_ID)).isEqualTo(1);
    }

    @Test
    @DisplayName("Multiple queued tasks → all messages in SQS")
    void multipleQueuedTasksShouldAllAppearInQueue() {
        for (int i = 0; i < 3; i++) {
            String json = """
                    {
                        "imagePath": "/test/room.jpg",
                        "resolution": "1K",
                        "mode": "Fast"
                    }""";

            MvcTestResult result = postGenerate(json);
            assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        }

        assertThat(getTaskCountForUser(TEST_USER_ID)).isEqualTo(3);

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            var messages = queueClient.receiveBatch("design-queue", TaskCreatedEvent.class, 10);
            assertThat(messages).hasSize(3);
        });
    }

    @Test
    @DisplayName("Queued task metadata should contain userId and imagePath")
    void queuedTaskMetadataShouldBePreserved() {
        String json = """
                {
                    "imagePath": "/test/specific-room.jpg",
                    "presetSlug": "scandinavian-minimal",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        MvcTestResult result = postGenerate(json);
        assertThat(result).hasStatus(HttpStatus.ACCEPTED);

        String taskId = extractField(result, "taskId");

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            ReceivedMessage<TaskCreatedEvent> msg =
                    queueClient.receive("design-queue", TaskCreatedEvent.class);
            assertThat(msg).isNotNull();
            assertThat(msg.payload().getTaskId()).isEqualTo(taskId);
            assertThat(msg.payload().getUserId()).isEqualTo(TEST_USER_ID);
            assertThat(msg.payload().getImagePath()).isEqualTo("/test/specific-room.jpg");
        });
    }

    @Test
    @DisplayName("Task status endpoint should return PENDING for queued task")
    void taskStatusEndpointShouldReturnPendingForQueuedTask() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        MvcTestResult generateResult = postGenerate(json);
        assertThat(generateResult).hasStatus(HttpStatus.ACCEPTED);
        String taskId = extractField(generateResult, "taskId");

        MvcTestResult statusResult = mockMvcTester
                .get()
                .uri("/api/v1/design/task/{taskId}/status", taskId)
                .exchange();

        assertThat(statusResult).hasStatusOk();
        assertThat(extractField(statusResult, "status")).isEqualTo("PENDING");
    }
}
