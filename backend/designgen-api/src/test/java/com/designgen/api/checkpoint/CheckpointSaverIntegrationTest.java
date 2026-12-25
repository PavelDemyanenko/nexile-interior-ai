package com.designgen.api.checkpoint;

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
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.MemorySaver;
import org.bsc.langgraph4j.checkpoint.PostgresSaver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;

import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Checkpoint Saver Integration Tests (PostgresSaver)")
@TestPropertySource(properties = "llm.provider=scripted")
class CheckpointSaverIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    @Qualifier("design-checkpoint")
    private BaseCheckpointSaver checkpointSaver;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "PROFI", 200, 0, 0);
    }

    @Test
    @DisplayName("After graph execution: checkpoints persisted in lg4jcheckpoint, thread released")
    void shouldPersistCheckpointsAfterGraphExecution() {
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

        String taskId = jdbc.queryForObject(
                "SELECT task_id FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID);

        Integer checkpointCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lg4jcheckpoint c " +
                "JOIN lg4jthread t ON c.thread_id = t.thread_id " +
                "WHERE t.thread_name = ?",
                Integer.class, taskId);
        assertThat(checkpointCount)
                .as("Checkpoints should be persisted for thread %s", taskId)
                .isGreaterThan(0);

        Integer releasedCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lg4jthread WHERE thread_name = ? AND is_released = TRUE",
                Integer.class, taskId);
        assertThat(releasedCount)
                .as("Thread should be released (is_released=true) after graph completion (releaseThread=true)")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Checkpoint state_data contains serialized DesignState with taskId")
    void shouldSerializeDesignStateInCheckpoint() {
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

        String taskId = jdbc.queryForObject(
                "SELECT task_id FROM designgen.design_task WHERE user_id = ? ORDER BY started_at DESC LIMIT 1",
                String.class, TEST_USER_ID);

        String stateContentType = jdbc.queryForObject(
                "SELECT c.state_content_type FROM lg4jcheckpoint c " +
                "JOIN lg4jthread t ON c.thread_id = t.thread_id " +
                "WHERE t.thread_name = ? ORDER BY c.saved_at DESC LIMIT 1",
                String.class, taskId);
        assertThat(stateContentType)
                .as("Checkpoint should store content_type from stateSerializer")
                .isEqualTo("application/octet-stream");

        String nodeId = jdbc.queryForObject(
                "SELECT c.node_id FROM lg4jcheckpoint c " +
                "JOIN lg4jthread t ON c.thread_id = t.thread_id " +
                "WHERE t.thread_name = ? ORDER BY c.saved_at DESC LIMIT 1",
                String.class, taskId);
        assertThat(nodeId)
                .as("Last checkpoint should be after FormatResponseNode")
                .isEqualTo("formatResponseNode");
    }

    @Test
    @DisplayName("PostgresSaver bean is created (not MemorySaver fallback)")
    void shouldCreatePostgresSaverBean() {
        assertThat(checkpointSaver)
                .as("Checkpoint saver should be PostgresSaver when checkpoint-saver.enabled=true")
                .isInstanceOf(PostgresSaver.class)
                .isNotInstanceOf(MemorySaver.class);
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
                                        "{\"prompt\": \"Скандинавская гостиная\"}")))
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
