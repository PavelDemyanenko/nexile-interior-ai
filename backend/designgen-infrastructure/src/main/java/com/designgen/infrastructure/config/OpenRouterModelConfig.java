package com.designgen.infrastructure.config;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.Map;

/**
 * The text-reasoning/tool-orchestration {@link ChatModel} the ReAct loop runs on when
 * {@code llm.provider=openrouter}: the same Gemini model {@link ChatModelConfig} builds against
 * Google's API, but reached through OpenRouter's OpenAI-compatible endpoint. Google's API is not
 * reachable from Yandex Cloud, OpenRouter (through the operator's proxy, see
 * {@code openrouter.api-base-url}) is - so with this provider the application needs no Google
 * credentials at all. Image generation itself is {@code OpenRouterAiGateway}; product embeddings
 * are {@link ProductEmbeddingConfig}.
 */
@Configuration
@ConditionalOnProperty(name = "llm.provider", havingValue = "openrouter")
public class OpenRouterModelConfig {

    @Bean
    @Primary
    @Qualifier("reasoningChatModel")
    public ChatModel reasoningChatModel(
            ToolCallingManager toolCallingManager,
            @Value("${openrouter.api-key:}") String apiKey,
            @Value("${openrouter.api-base-url:https://openrouter.ai/api/v1}") String baseUrl,
            @Value("${openrouter.reasoning-model:google/gemini-2.5-flash}") String model,
            @Value("${spring.ai.reasoning.temperature:0.7}") double temperature) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "llm.provider=openrouter is active but openrouter.api-key (OPENROUTER_API_KEY) is not set");
        }
        return OpenAiChatModel.builder()
                .toolCallingManager(toolCallingManager)
                .options(OpenAiChatOptions.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .model(model)
                        .temperature(temperature)
                        // NO response_format here: since 2026-11-04 Google AI Studio rejects function calling combined with
                        // a JSON response mime type ("Function calling with a response mime type: 'application/json' is
                        // unsupported", HTTP 400 for every generation) and the ReAct loop always passes tools. The final
                        // JSON summary is asked for in the prompt and extracted tolerantly (ReActNode#extractJsonObject:
                        // ```json fences, prose around the object).
                        // Only route to endpoints that really support the parameters above (tools, temperature).
                        .extraBody(Map.of("provider", Map.of("require_parameters", true)))
                        .build())
                .build();
    }
}
