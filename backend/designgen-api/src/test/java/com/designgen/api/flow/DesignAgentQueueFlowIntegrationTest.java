package com.designgen.api.flow;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.designgen.api.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end queue flow: POST /generate → 202 PENDING → TaskProducer → SQS
 * → SqsTaskConsumer.pollQueue → TaskHandler.handleTask → DesignGeneratorService.processTask
 * → real DesignAgent (LangGraph) → COMPLETED in DB + gallery.
 *
 * Only the LLM ChatModel is scripted; everything else (SQS, DB, credit logic,
 * agent graph, S3 upload) is real.
 */
@DisplayName("Full Queue Flow: SQS → Consumer → DesignAgent E2E Integration Test")
@TestPropertySource(properties = {
        "queue.provider=yandex-mq",
        "queue.producer.enabled=true",
        "queue.consumer.enabled=true",
        "queue.consumer.poll-interval=1",
        "llm.provider=scripted",
        // rawAiGateway falls back to MockAiGateway here (no google-genai, not mocked
        // by this test) whose default delay is 60s - the same value these tests'
        // own await().atMost(60s) polls used to race against with zero margin.
        "mock.generation.delay.ms=500"
})
class DesignAgentQueueFlowIntegrationTest extends BaseIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "PROFI", 200, 0, 0);
    }

    @Test
    @DisplayName("Full flow: POST /generate → 202 PENDING → SQS → consumer processes → COMPLETED + credits spent")
    void shouldCompleteFullQueueFlowFromApiToFinishedTask() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        MvcTestResult result = mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();

        assertThat(result).hasStatus(org.springframework.http.HttpStatus.ACCEPTED);

        String body = getBody(result);
        String taskId = extractField(body, "taskId");
        assertThat(taskId).isNotNull();
        assertThat(extractField(body, "status")).isEqualTo("PENDING");
        assertThat(getTaskStatus(taskId)).isEqualTo("PENDING");

        await().atMost(Duration.ofSeconds(60))
                .pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> {
                    assertThat(getTaskStatus(taskId)).isEqualTo("COMPLETED");
                });

        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofSeconds(1))
                .untilAsserted(() -> {
                    assertThat(getCreditBalance(TEST_USER_ID)).isEqualTo(92);
                });
        assertThat(getGalleryCountForUser(TEST_USER_ID)).isGreaterThan(0);

        String finalImagePath = jdbcTemplate.queryForObject(
                "SELECT final_image_path FROM designgen.design_task WHERE task_id = ?",
                String.class, taskId);
        assertThat(finalImagePath).isNotNull();
    }

    @Test
    @DisplayName("Multiple queued tasks → all processed via SQS consumer")
    void shouldProcessMultipleQueuedTasks() {
        for (int i = 0; i < 3; i++) {
            String json = """
                    {
                        "imagePath": "/test/room.jpg",
                        "resolution": "1K",
                        "mode": "Fast"
                    }""";

            MvcTestResult result = mockMvcTester
                    .post()
                    .uri("/api/v1/design/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .exchange();

            assertThat(result).hasStatus(org.springframework.http.HttpStatus.ACCEPTED);
        }

        assertThat(getTaskCountForUser(TEST_USER_ID)).isEqualTo(3);

        await().atMost(Duration.ofSeconds(90))
                .pollInterval(Duration.ofSeconds(3))
                .untilAsserted(() -> {
                    int completed = jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM designgen.design_task WHERE user_id = ? AND status = 'COMPLETED'",
                            Integer.class, TEST_USER_ID);
                    assertThat(completed).isEqualTo(3);
                });

        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofSeconds(1))
                .untilAsserted(() -> {
                    assertThat(getCreditBalance(TEST_USER_ID)).isEqualTo(82);
                });
    }

    private String getBody(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String extractField(String json, String field) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return node.get(field).asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract field " + field, e);
        }
    }

    @TestConfiguration
    static class ScriptedLlmConfig {

        @Bean
        @Qualifier("reasoningChatModel")
        ChatModel reasoningChatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    List<Message> messages = prompt.getInstructions();
                    boolean hasToolResponse = messages.stream()
                            .anyMatch(m -> m instanceof ToolResponseMessage);
                    if (!hasToolResponse) {
                        AssistantMessage toolCallMsg = AssistantMessage.builder()
                                .toolCalls(List.of(new AssistantMessage.ToolCall(
                                        "call-1", "function", "generateImage",
                                        "{\"prompt\": \"Сделай скандинавскую гостиную\"}")))
                                .build();
                        return new ChatResponse(List.of(new Generation(toolCallMsg)));
                    }
                    AssistantMessage finalMsg = new AssistantMessage(
                            "{\"generatedImagePath\":\"generated/result.png\","
                                    + "\"style\":\"scandinavian\",\"mood\":\"calm\",\"roomType\":\"living\"}");
                    return new ChatResponse(List.of(new Generation(finalMsg)));
                }

                @Override
                public Flux<ChatResponse> stream(Prompt prompt) {
                    return Flux.empty();
                }

                @Override
                public ChatOptions getDefaultOptions() {
                    // ReActNode derives its tool options from the reasoning model's default options
                    return ToolCallingChatOptions.builder().build();
                }
            };
        }

        @Bean
        @Qualifier("imageChatModel")
        ChatModel imageChatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    Media image = Media.builder()
                            .mimeType(Media.Format.IMAGE_PNG)
                            .data(new byte[]{1, 2, 3, 4, 5})
                            .build();
                    AssistantMessage imageMsg = AssistantMessage.builder()
                            .content("generated image")
                            .media(List.of(image))
                            .build();
                    return new ChatResponse(List.of(new Generation(imageMsg)));
                }

                @Override
                public Flux<ChatResponse> stream(Prompt prompt) {
                    return Flux.empty();
                }

                @Override
                public ChatOptions getDefaultOptions() {
                    return null;
                }
            };
        }
    }
}
