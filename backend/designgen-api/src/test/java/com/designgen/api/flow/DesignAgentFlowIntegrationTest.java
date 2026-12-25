package com.designgen.api.flow;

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
import org.springframework.ai.content.Media;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;

import reactor.core.publisher.Flux;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end test that runs the REAL DesignAgent (full LangGraph flow:
 * ReActNode -> ImageGenerationTool -> FormatResponseNode) with ONLY the LLM
 * ChatModel (reasoning + image) and the GenAI Client mocked.
 *
 * Verifies: image is "rendered" and uploaded to S3, credits are spent, the task
 * is persisted as COMPLETED and added to the gallery.
 */
@DisplayName("Real DesignAgent Flow Integration Tests")
@TestPropertySource(properties = "llm.provider=scripted")
class DesignAgentFlowIntegrationTest extends BaseIntegrationTest {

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
    @DisplayName("Full real flow: image generated to S3, credits spent, task COMPLETED")
    void shouldRunFullRealFlowWithOnlyLlmMocked() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        assertTrue(getTaskCountForUser(TEST_USER_ID) > 0,
                "Real flow should persist a design task");

        assertEquals(92, getCreditBalance(TEST_USER_ID),
                "8 credits (2K Fast = 4 base x 2) should be spent after image generation");

        assertTrue(getGalleryCountForUser(TEST_USER_ID) > 0,
                "Completed generation should be added to the gallery");

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID);
        assertEquals("COMPLETED", status, "Task should end COMPLETED");

        String finalImagePath = jdbcTemplate.queryForObject(
                "SELECT final_image_path FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID);
        assertNotNull(finalImagePath, "Task should have a final image path");
    }

    @TestConfiguration
    static class ScriptedLlmConfig {

        private final AtomicInteger reasoningCalls = new AtomicInteger();

        @Bean
        @Qualifier("reasoningChatModel")
        ChatModel reasoningChatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    int call = reasoningCalls.incrementAndGet();
                    if (call == 1) {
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
