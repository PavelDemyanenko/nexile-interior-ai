package com.designgen.infrastructure.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.designgen.infrastructure.yandex.IamTokenProvider;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.interceptor.Context;
import software.amazon.awssdk.core.interceptor.ExecutionAttributes;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.http.SdkHttpRequest;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "storage.auth-mode", havingValue = "iam-token")
public class YandexS3Config {

    @Value("${storage.endpoint:https://storage.yandexcloud.net}")
    private String endpoint;

    @Value("${storage.region:ru-central1}")
    private String region;

    @Value("${storage.bucket:designs}")
    private String bucket;

    @Value("${storage.access-key:}")
    private String accessKey;

    @Value("${storage.secret-key:}")
    private String secretKey;

    @Bean
    @Primary
    public S3Client s3ClientIam(IamTokenProvider iamTokenProvider) {
        log.info("S3Client configured with IAM token auth: endpoint={}, region={}", endpoint, region);
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(AnonymousCredentialsProvider.create())
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .overrideConfiguration(config -> config.addExecutionInterceptor(
                        new IamTokenAuthInterceptor(iamTokenProvider)))
                .build();
    }

    @Bean
    @Primary
    public S3AsyncClient s3AsyncClientIam(IamTokenProvider iamTokenProvider) {
        log.info("S3AsyncClient configured with IAM token auth: endpoint={}, region={}", endpoint, region);
        return S3AsyncClient.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(AnonymousCredentialsProvider.create())
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .overrideConfiguration(config -> config.addExecutionInterceptor(
                        new IamTokenAuthInterceptor(iamTokenProvider)))
                .build();
    }

    @Bean
    @Primary
    public S3Presigner s3PresignerIam() {
        log.info("S3Presigner configured for IAM token mode with static keys for SigV4: endpoint={}, region={}", endpoint, region);
        return S3Presigner.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build();
    }

    private static class IamTokenAuthInterceptor implements ExecutionInterceptor {

        private final IamTokenProvider iamTokenProvider;

        public IamTokenAuthInterceptor(IamTokenProvider iamTokenProvider) {
            this.iamTokenProvider = iamTokenProvider;
        }

        @Override
        public SdkHttpRequest modifyHttpRequest(
                Context.ModifyHttpRequest context,
                ExecutionAttributes attributes) {
            String iamToken = iamTokenProvider.getToken();
            return context.httpRequest().toBuilder()
                    .putHeader("Authorization", "Bearer " + iamToken)
                    .build();
        }
    }
}
