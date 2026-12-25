package com.designgen.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import com.designgen.infrastructure.pay.MockPaymentVerificationService;
import com.designgen.infrastructure.pay.PaymentVerificationService;

import lombok.extern.slf4j.Slf4j;

/**
 * Default payment wiring. {@link PaymentVerificationService} is the provider-agnostic seam: a real
 * store integration (server-to-server purchase verification) is a separate {@code @Bean} that wins
 * over the mock via {@link ConditionalOnMissingBean}. With no provider present the mock is used so
 * the whole confirm flow (endpoint -> processor -> credit/subscription grant -> DB row) can be
 * smoke-tested end to end without any external credentials.
 *
 * <p>The mock reports every invoice as paid, so it must never run in production: the bean below
 * refuses to start under a prod profile unless a real provider bean is present.
 */
@Slf4j
@Configuration
public class PaymentConfig {

    @Bean
    @ConditionalOnMissingBean
    public PaymentVerificationService mockPaymentVerificationService(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("yc-prod", "prod"))) {
            throw new IllegalStateException("No PaymentVerificationService provider is configured and the mock"
                    + " treats every invoice as paid - refusing to start in production. Add a real provider bean"
                    + " (server-to-server purchase verification) and set billing.enabled=true.");
        }
        log.info("No payment provider configured - using MockPaymentVerificationService"
                + " (always reports invoices as paid; dev/test only)");
        return new MockPaymentVerificationService();
    }
}
