package com.designgen.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Manual check against the real OpenRouter (costs a fraction of a cent): only runs when
 * OPENROUTER_API_KEY is set. From a Russian IP OpenRouter answers 403, so run it through a proxy
 * abroad: {@code JAVA_TOOL_OPTIONS="-Dhttps.proxyHost=... -Dhttps.proxyPort=..."}, or set
 * OPENROUTER_API_BASE_URL to the reverse proxy.
 */
@DisplayName("OpenRouter live checks (manual)")
@EnabledIfEnvironmentVariable(named = "OPENROUTER_API_KEY", matches = ".+")
class OpenRouterLiveTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(OpenRouterModelConfig.class, ProductEmbeddingConfig.class)
            .withBean(ToolCallingManager.class, () -> mock(ToolCallingManager.class))
            .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
            .withPropertyValues(
                    "llm.provider=openrouter",
                    "openrouter.api-key=" + System.getenv("OPENROUTER_API_KEY"),
                    "openrouter.api-base-url=" + System.getenv().getOrDefault(
                            "OPENROUTER_API_BASE_URL", "https://openrouter.ai/api/v1"),
                    "product-matching.embeddings.enabled=true");

    @Test
    @DisplayName("embeddings come back as 768-dimensional vectors")
    void embeddingsAre768Dimensional() {
        runner.run(context -> {
            EmbeddingModel model = context.getBean("productEmbeddingModel", EmbeddingModel.class);
            List<float[]> vectors = model.embed(List.of("Скандинавский диван серого цвета", "Лампа торшер в стиле лофт"));
            assertThat(vectors).hasSize(2);
            assertThat(vectors.get(0)).hasSize(768);
        });
    }

    @Test
    @DisplayName("the reasoning model answers a plain prompt")
    void reasoningModelAnswers() {
        runner.run(context -> {
            ChatModel model = context.getBean("reasoningChatModel", ChatModel.class);
            String answer = model.call(new Prompt("Ответь одним словом: столица Франции?"))
                    .getResult().getOutput().getText();
            assertThat(answer).containsIgnoringCase("париж");
        });
    }
}
