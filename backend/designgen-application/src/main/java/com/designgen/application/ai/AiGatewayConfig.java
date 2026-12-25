package com.designgen.application.ai;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;

/**
 * Wires the AI gateway layer:
 *
 * <ol>
 *   <li>Registers a fallback {@link MockAiGateway} bean named
 *       {@code "rawAiGateway"} when no provider-specific adapter
 *       (e.g. {@link GoogleGenAiGateway}) is active.</li>
 *   <li>Creates a Resilience4j {@link RateLimiter} configured from
 *       {@code ai.rate-limiter.*} properties.</li>
 *   <li>Wraps the raw gateway in a {@link ThrottledAiGateway} decorator
 *       exposed as the {@code @Primary} {@link AiGateway} bean — this is
 *       what {@code ImageGenerationTool} and {@code BatchAggregator}
 *       inject.</li>
 * </ol>
 */
@Configuration
public class AiGatewayConfig {

    @Bean("rawAiGateway")
    @ConditionalOnMissingBean(name = "rawAiGateway")
    public AiGateway mockAiGateway(
            @Value("${mock.generation.delay.ms:60000}") long generationDelayMs) {
        return new MockAiGateway(generationDelayMs);
    }

    @Bean("aiRateLimiter")
    public RateLimiter aiRateLimiter(
            @Value("${ai.rate-limiter.limit-for-period:1000}") int limitForPeriod,
            @Value("${ai.rate-limiter.period:1m}") Duration period,
            @Value("${ai.rate-limiter.timeout:30s}") Duration timeout,
            @Value("${ai.rate-limiter.enabled:true}") boolean enabled) {

        RateLimiterConfig config = RateLimiterConfig.custom()
                .limitForPeriod(enabled ? limitForPeriod : Integer.MAX_VALUE)
                .limitRefreshPeriod(period)
                .timeoutDuration(timeout)
                .build();

        return RateLimiter.of("aiGateway", config);
    }

    @Bean
    @Primary
    public AiGateway throttledAiGateway(
            @Qualifier("rawAiGateway") AiGateway rawGateway,
            @Qualifier("aiRateLimiter") RateLimiter rateLimiter) {
        return new ThrottledAiGateway(rawGateway, rateLimiter);
    }
}
