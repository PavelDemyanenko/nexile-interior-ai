package com.designgen.api.config;

import org.springframework.context.annotation.Configuration;

/**
 * Test configuration. Previously provided Mockito mock beans for
 * {@code com.google.genai.Client} and {@code com.google.genai.Models} —
 * these are no longer needed because {@code ImageGenerationTool} and
 * {@code BatchAggregator} now depend on the provider-agnostic
 * {@link com.designgen.application.ai.AiGateway} abstraction, and the
 * fallback {@link com.designgen.application.ai.MockAiGateway} is
 * auto-configured via {@code @ConditionalOnMissingBean} for all
 * non-{@code google-genai} providers (including test profiles).
 */
@Configuration
public class TestConfig {
}
