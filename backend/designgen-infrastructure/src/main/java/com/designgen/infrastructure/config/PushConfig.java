package com.designgen.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.designgen.infrastructure.push.LoggingPushService;
import com.designgen.infrastructure.push.PushService;

import lombok.extern.slf4j.Slf4j;

/**
 * Default push wiring. {@link PushService} is the provider-agnostic seam: a real transport
 * (FCM / a store push SDK / …) is a separate {@code @Bean} that wins over the logging fallback via
 * {@link ConditionalOnMissingBean}. With no transport present, pushes are logged, not sent.
 */
@Slf4j
@Configuration
public class PushConfig {

    @Bean
    @ConditionalOnMissingBean
    public PushService loggingPushService() {
        log.info("No push provider configured - using LoggingPushService (pushes logged, not sent)");
        return new LoggingPushService();
    }
}
