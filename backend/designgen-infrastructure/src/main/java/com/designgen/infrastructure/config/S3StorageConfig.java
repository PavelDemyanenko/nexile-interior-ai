package com.designgen.infrastructure.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Slf4j
@Configuration
@ConditionalOnExpression("'${storage.provider:s3}' == 's3' and '${storage.auth-mode:static-key}' == 'static-key'")
public class S3StorageConfig {

    @Value("${storage.endpoint:http://localhost:9000}")
    private String endpoint;

    /**
     * Endpoint baked into presigned URLs handed to browsers/mobile clients - must be
     * reachable from OUTSIDE the Docker network, unlike {@link #endpoint} (used by
     * S3Client/S3AsyncClient for the app's own internal MinIO calls, e.g. the
     * Docker-network hostname "minio"). Defaults to {@link #endpoint} so single-endpoint
     * deployments (prod, where the object storage endpoint is already publicly
     * reachable) need no extra config; local Docker Compose overrides this to
     * "http://localhost:9000" so browsers on the host can load the image.
     */
    @Value("${storage.public-endpoint:${storage.endpoint:http://localhost:9000}}")
    private String publicEndpoint;

    @Value("${storage.access-key:minioadmin}")
    private String accessKey;

    @Value("${storage.secret-key:minioadmin}")
    private String secretKey;

    @Value("${storage.region:ru-central1}")
    private String region;

    @Value("${storage.bucket:designs}")
    private String bucket;

    @Bean
    public S3Client s3Client() {
        log.info("S3Client configured: endpoint={}, bucket={}, region={}", endpoint, bucket, region);
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .forcePathStyle(true)
                .build();
    }

    @Bean
    public S3AsyncClient s3AsyncClient() {
        log.info("S3AsyncClient configured: endpoint={}, bucket={}, region={}", endpoint, bucket, region);
        return S3AsyncClient.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .forcePathStyle(true)
                .build();
    }

    @Bean
    public S3Presigner s3Presigner() {
        log.info("S3Presigner configured: publicEndpoint={}, bucket={}, region={}", publicEndpoint, bucket, region);
        return S3Presigner.builder()
                .endpointOverride(URI.create(publicEndpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build();
    }
}
