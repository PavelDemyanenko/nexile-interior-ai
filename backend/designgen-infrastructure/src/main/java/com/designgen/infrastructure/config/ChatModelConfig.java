package com.designgen.infrastructure.config;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.google.genai.Client;
import com.google.genai.Models;

/**
 * The text-reasoning/tool-orchestration {@link ChatModel} the ReAct loop runs on
 * ({@code reasoningChatModel}) when {@code llm.provider=google-genai}, built on Google's GenAI
 * client. With {@code llm.provider=openrouter} the reasoning model comes from
 * {@link OpenRouterModelConfig} instead and no Google client (or key) is needed at all - Google's
 * API is unreachable from Yandex Cloud, and {@code OpenRouterAiGateway} only handles the image call.
 */
@Configuration
@ConditionalOnExpression("'${llm.provider:}' == 'google-genai'")
public class ChatModelConfig {

    @Bean
    public Client googleGenAiClient(
            @Value("${spring.ai.google.genai.api-key:}") String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "google-genai provider is active but spring.ai.google.genai.api-key "
                            + "(GOOGLE_AI_API_KEY) is not set");
        }
        return Client.builder()
                .apiKey(apiKey)
                .build();
    }

    @Bean
    public Models googleGenAiModels(Client googleGenAiClient) {
        return googleGenAiClient.models;
    }

    @Bean
    @Primary
    @Qualifier("reasoningChatModel")
    public ChatModel reasoningChatModel(
            Client googleGenAiClient,
            org.springframework.ai.model.tool.ToolCallingManager toolCallingManager,
            @Value("${spring.ai.model.reasoning:gemini-2.5-flash}") String reasoningModel,
            @Value("${spring.ai.reasoning.temperature:0.7}") double reasoningTemperature) {
        return GoogleGenAiChatModel.builder()
                .genAiClient(googleGenAiClient)
                .toolCallingManager(toolCallingManager)
                .options(GoogleGenAiChatOptions.builder()
                        .model(reasoningModel)
                        .temperature(reasoningTemperature)
                        .build())
                .build();
    }

    @Bean
    @Qualifier("imageChatModel")
    public ChatModel imageChatModel(
            Client googleGenAiClient,
            @Value("${spring.ai.model.image:gemini-2.5-flash-image}") String imageModel,
            @Value("${spring.ai.image.temperature:0.9}") double imageTemperature) {
        return GoogleGenAiChatModel.builder()
                .genAiClient(googleGenAiClient)
                .options(GoogleGenAiChatOptions.builder()
                        .model(imageModel)
                        .temperature(imageTemperature)
                        .build())
                .build();
    }
}
