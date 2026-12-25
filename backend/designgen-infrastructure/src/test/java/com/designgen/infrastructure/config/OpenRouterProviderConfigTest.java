package com.designgen.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

@DisplayName("llm.provider=openrouter needs no Google credentials")
class OpenRouterProviderConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(OpenRouterModelConfig.class, ChatModelConfig.class, ProductEmbeddingConfig.class)
            .withBean(ToolCallingManager.class, () -> mock(ToolCallingManager.class))
            .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class));

    @Test
    @DisplayName("reasoning model is an OpenRouter chat model and no Google client exists")
    void reasoningModelWithoutGoogleKey() {
        runner.withPropertyValues("llm.provider=openrouter", "openrouter.api-key=test-key")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean("reasoningChatModel", ChatModel.class))
                            .isInstanceOf(OpenAiChatModel.class);
                    assertThat(context).doesNotHaveBean("googleGenAiClient");
                    assertThat(context).doesNotHaveBean("imageChatModel");
                });
    }

    @Test
    @DisplayName("a missing OpenRouter key fails fast at startup")
    void missingKeyFailsFast() {
        runner.withPropertyValues("llm.provider=openrouter")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("google-genai keeps using Google and does not create the OpenRouter model")
    void googleProviderUnchanged() {
        runner.withPropertyValues("llm.provider=google-genai", "spring.ai.google.genai.api-key=g-key")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean("googleGenAiClient");
                    assertThat(context.getBean("reasoningChatModel", ChatModel.class))
                            .isNotInstanceOf(OpenAiChatModel.class);
                });
    }

    @Test
    @DisplayName("product embeddings go through OpenRouter's gemini-embedding-001 when enabled")
    void embeddingsViaOpenRouter() {
        runner.withPropertyValues("llm.provider=openrouter", "openrouter.api-key=test-key",
                        "product-matching.embeddings.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean("productEmbeddingModel", EmbeddingModel.class))
                            .isInstanceOf(OpenAiEmbeddingModel.class);
                });
    }

    @Test
    @DisplayName("embeddings stay off when the flag is off or the provider is mock")
    void embeddingsInactive() {
        runner.withPropertyValues("llm.provider=openrouter", "openrouter.api-key=test-key")
                .run(context -> assertThat(context).doesNotHaveBean("productEmbeddingModel"));
        runner.withPropertyValues("llm.provider=mock", "product-matching.embeddings.enabled=true")
                .run(context -> assertThat(context).doesNotHaveBean("productEmbeddingModel"));
    }
}
