package com.designgen.api.ai;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.application.ai.AiGateway;
import com.designgen.application.ai.RateLimitExhaustedException;

import reactor.core.publisher.Flux;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Integration tests for the AI rate-limiter auto-switch flow.
 *
 * <p>Runs with real Testcontainers (PostgreSQL 15, LocalStack S3/SQS, Redis 7)
 * and the real Spring context — including the actual {@link ThrottledAiGateway}
 * decorator wrapping a mocked raw {@link AiGateway}.
 *
 * <p>What's real:
 * <ul>
 *   <li>Full HTTP request → DesignController → DesignGeneratorService</li>
 *   <li>TaskProcessor → DesignAgent → ReActNode (real LangGraph4j graph)</li>
 *   <li>ThrottledAiGateway + Resilience4j RateLimiter (real)</li>
 *   <li>Credit account, subscription, task persistence (real DB)</li>
 *   <li>Redis notification (real Redis)</li>
 * </ul>
 *
 * <p>What's mocked:
 * <ul>
 *   <li>{@code rawAiGateway} (the delegate inside ThrottledAiGateway) —
 *       throws {@link RateLimitExhaustedException} to simulate rate limit hit.</li>
 *   <li>{@code reasoningChatModel} — scripted to call generateImage tool
 *       then return final JSON.</li>
 * </ul>
 */
@DisplayName("AI Rate Limiter Integration Tests (Testcontainers)")
@TestPropertySource(properties = {
        "llm.provider=scripted"
})
class AiGatewayRateLimitIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";

    @MockitoBean(name = "rawAiGateway")
    private AiGateway rawAiGateway;

    @Autowired
    private AiGateway throttledGateway;

    @Autowired
    private ApplicationContext context;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.reset(rawAiGateway);
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "PROFI", 200, 0, 0);
    }

    @Test
    @DisplayName("Rate limit exhausted during Fast generation → task auto-switched to RELAX")
    void rateLimitShouldAutoSwitchTaskToRelax() {
        when(rawAiGateway.generateDesign(any()))
                .thenThrow(new RateLimitExhaustedException(
                        "AI provider rate limit exhausted (timeout exceeded). "
                                + "Task will be auto-switched to Relax mode."));

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "1K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID);
        assertEquals("RELAX", status,
                "Task should be auto-switched to RELAX when rate limit is hit");
    }

    @Test
    @DisplayName("Rate limit auto-switch → credits NOT spent")
    void rateLimitShouldNotSpendCredits() {
        when(rawAiGateway.generateDesign(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "1K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        assertEquals(100, getCreditBalance(TEST_USER_ID),
                "Credits should NOT be spent when task is auto-switched to Relax");
    }

    @Test
    @DisplayName("Rate limit auto-switch → NO gallery entry created")
    void rateLimitShouldNotCreateGalleryEntry() {
        when(rawAiGateway.generateDesign(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "1K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        assertEquals(0, getGalleryCountForUser(TEST_USER_ID),
                "Gallery entry should NOT be created for rate-limit auto-switched task");
    }

    @Test
    @DisplayName("Batch operations (submitBatch, checkBatchJob) bypass rate limiter")
    void batchOperationsShouldBypassRateLimiter() {
        when(rawAiGateway.submitBatch(any()))
                .thenReturn(new AiGateway.BatchJobResult("batch-job-001"));
        when(rawAiGateway.checkBatchJob(any()))
                .thenReturn(new AiGateway.BatchJobCheckResult(
                        AiGateway.BatchStatus.RUNNING, null, null));
        when(rawAiGateway.generateDesign(any()))
                .thenThrow(new RateLimitExhaustedException("Rate limit exhausted"));

        // generateDesign is throttled — rawAiGateway throws RateLimitExhausted,
        // which propagates through ThrottledAiGateway (permit acquired, but delegate throws)
        assertThrows(RateLimitExhaustedException.class, () ->
                throttledGateway.generateDesign(
                        new AiGateway.GenerationRequest("test", 0.9f, "model")));

        // submitBatch is NOT throttled — delegates directly to rawAiGateway
        AiGateway.BatchJobResult batchResult = throttledGateway.submitBatch(
                new AiGateway.BatchRequest(
                        "test-batch",
                        List.of(new AiGateway.BatchItem(
                                "task-1", "prompt", java.util.Map.of())),
                        null, null, 0.9f, "model"));
        assertEquals("batch-job-001", batchResult.jobName());

        // checkBatchJob is NOT throttled — delegates directly to rawAiGateway
        AiGateway.BatchJobCheckResult checkResult = throttledGateway.checkBatchJob("batch-job-001");
        assertEquals(AiGateway.BatchStatus.RUNNING, checkResult.status());

        verify(rawAiGateway).submitBatch(any());
        verify(rawAiGateway).checkBatchJob("batch-job-001");
    }

    @Test
    @DisplayName("ThrottledAiGateway is the @Primary AiGateway bean")
    void throttledGatewayShouldBePrimaryBean() {
        assertEquals(com.designgen.application.ai.ThrottledAiGateway.class,
                throttledGateway.getClass(),
                "The primary AiGateway bean should be ThrottledAiGateway");
    }

    @TestConfiguration
    static class ScriptedLlmConfig {

        @Bean
        @Qualifier("reasoningChatModel")
        ChatModel reasoningChatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    AssistantMessage toolCallMsg = AssistantMessage.builder()
                            .toolCalls(List.of(new AssistantMessage.ToolCall(
                                    "call-1", "function", "generateImage",
                                    "{\"prompt\": \"Сделай скандинавскую гостиную\"}")))
                            .build();
                    return new ChatResponse(List.of(new Generation(toolCallMsg)));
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
                    org.springframework.ai.content.Media image = org.springframework.ai.content.Media.builder()
                            .mimeType(org.springframework.ai.content.Media.Format.IMAGE_PNG)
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
