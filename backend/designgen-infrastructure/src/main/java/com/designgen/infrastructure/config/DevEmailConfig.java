package com.designgen.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.LoggingEmailService;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "email.enabled", havingValue = "false", matchIfMissing = true)
public class DevEmailConfig {

    @Bean
    public EmailService logEmailService() {
        log.info("Email service disabled - using LoggingEmailService (emails logged, not sent)");
        return new LoggingEmailService();
    }
}
