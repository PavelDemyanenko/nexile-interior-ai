package com.designgen.infrastructure.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "queue.provider", havingValue = "yandex-mq")
public class SqsQueueConfig {

    @Value("${queue.yandex.endpoint}")
    private String endpoint;

    @Value("${queue.yandex.region}")
    private String region;

    @Value("${queue.yandex.access-key}")
    private String accessKey;

    @Value("${queue.yandex.secret-key}")
    private String secretKey;

    @Bean
    public SqsClient sqsClient() {
        log.info("SqsClient configured: endpoint={}, region={}", endpoint, region);
        return SqsClient.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .build();
    }
}