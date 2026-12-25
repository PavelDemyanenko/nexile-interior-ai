package com.designgen.infrastructure.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.EmailTemplateRenderer;
import com.designgen.infrastructure.mail.PostboxEmailService;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;

/**
 * Real email delivery via Yandex Cloud Postbox (SES-v2-compatible). Active when email is
 * enabled and no other provider is explicitly selected - {@code email.provider=smtp}
 * (see {@link SmtpEmailConfig}) opts into a local SMTP catch-all instead, for dev.
 */
@Slf4j
@Configuration
@ConditionalOnExpression("${email.enabled:false} and !'${email.provider:postbox}'.equals('smtp')")
public class PostboxEmailConfig {

    @Value("${email.postbox.endpoint:https://postbox.cloud.yandex.net}")
    private String endpoint;

    @Value("${email.postbox.region:ru-central1}")
    private String region;

    @Value("${email.postbox.access-key:}")
    private String accessKey;

    @Value("${email.postbox.secret-key:}")
    private String secretKey;

    @Value("${email.postbox.from-address:}")
    private String fromAddress;

    @Bean
    public SesV2Client sesV2Client() {
        log.info("Postbox SesV2Client configured: endpoint={}, region={}", endpoint, region);
        return SesV2Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .build();
    }

    @Bean
    public EmailService postboxEmailService(SesV2Client sesV2Client, EmailTemplateRenderer renderer) {
        log.info("Postbox EmailService enabled, from={}", fromAddress);
        return new PostboxEmailService(sesV2Client, fromAddress, renderer);
    }
}
