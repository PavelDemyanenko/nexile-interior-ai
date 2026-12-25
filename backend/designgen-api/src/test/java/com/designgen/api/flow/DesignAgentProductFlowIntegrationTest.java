package com.designgen.api.flow;

import java.math.BigDecimal;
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
 * ReActNode -> ProductTool + ImageGenerationTool -> FormatResponseNode) with
 * ONLY the LLM ChatModel (reasoning + image) and the GenAI Client mocked.
 *
 * Verifies the product branch of the agent flow: the reasoning model first
 * invokes the ProductTool (findProductsByStyle) against the real DB, then
 * generates an image, and the discovered products flow through the state into
 * the final formatted task answer.
 */
@DisplayName("Real DesignAgent Product Flow Integration Tests")
@TestPropertySource(properties = "llm.provider=scripted")
class DesignAgentProductFlowIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";
    private static final String STYLE = "Скандинавский";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        jdbcTemplate.execute("DELETE FROM designgen.product");
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "PROFI", 200, 0, 0);
        insertProduct("prod-101", "Скандинавский диван", "sofa", 45000);
        insertProduct("prod-102", "Скандинавское кресло", "armchair", 12000);
    }

    @Test
    @DisplayName("Anchor/context products of the chosen preset appear in the final task answer")
    void shouldFindProductsAndIncludeThemInFinalAnswer() {
        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "presetSlug": "scandi-boho",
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

        assertEquals("COMPLETED", jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID),
                "Task should end COMPLETED");

        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT final_image_path FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID),
                "Task should have a final image path");

        String description = jdbcTemplate.queryForObject(
                "SELECT description FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID);
        assertNotNull(description, "Task should have a formatted description");
        assertTrue(description.contains("Подобрано товаров: 2"),
                "Final answer should mention the 2 anchor/context products matched for the preset, but was: " + description);
    }

    private void insertProduct(String productId, String name, String category, int price) {
        jdbcTemplate.update(
                "INSERT INTO designgen.product "
                        + "(product_id, name, description, category, style, color, material, price, "
                        + " image_url, purchase_url, relevance_score, popularity, in_stock) "
                        + "VALUES (?, ?, ?, ?, ?, 'Серый', 'Ткань, дерево', ?, "
                        + " 'https://storage.example/products/' || ?, 'https://market.example/product/' || ?, "
                        + " 0.9, 10, true) "
                        + "ON CONFLICT (product_id) DO UPDATE SET "
                        + " name = EXCLUDED.name, style = EXCLUDED.style, "
                        + " category = EXCLUDED.category, price = EXCLUDED.price, in_stock = true",
                productId, name, "Тестовый товар в " + STYLE + " стиле", category, STYLE, new BigDecimal(price),
                productId, productId);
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
                        AssistantMessage imageCall = AssistantMessage.builder()
                                .toolCalls(List.of(new AssistantMessage.ToolCall(
                                        "call-1", "function", "generateImage",
                                        "{\"prompt\": \"Сделай скандинавскую гостиную\"}")))
                                .build();
                        return new ChatResponse(List.of(new Generation(imageCall)));
                    }
                    // Товары НЕ возвращаются рассуждающей моделью вручную: они
                    // автоматически извлекаются ImageGenerationTool из текстового
                    // описания, которое image model вернула вместе с картинкой.
                    AssistantMessage finalMsg = new AssistantMessage(
                            "{\"generatedImagePath\":\"generated/result.png\","
                                    + "\"style\":\"Скандинавский\",\"mood\":\"спокойный\","
                                    + "\"roomType\":\"гостиная\"}"
                                    + "");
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
