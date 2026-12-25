package com.designgen.infrastructure.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Slf4j
@Service
@ConditionalOnProperty(name = "storage.provider", havingValue = "s3", matchIfMissing = true)
public class S3StorageClient implements StorageService {

    private final S3AsyncClient s3AsyncClient;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucket;

    public S3StorageClient(
            S3AsyncClient s3AsyncClient,
            S3Client s3Client,
            S3Presigner s3Presigner,
            @Value("${storage.bucket:designs}") String bucket) {
        this.s3AsyncClient = s3AsyncClient;
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.bucket = bucket;
    }

    @Override
    public void upload(String path, byte[] content, String contentType) {
        log.info("S3 upload: path={}, size={} bytes, contentType={}", path, content.length, contentType);
        try {
            s3AsyncClient.putObject(
                    PutObjectRequest.builder().bucket(bucket).key(path).contentType(contentType).build(),
                    AsyncRequestBody.fromBytes(content)).join();
        } catch (Exception e) {
            log.error("S3 upload failed: path={}", path, e);
            throw new RuntimeException("Storage upload failed: " + path, e);
        }
    }

    @Override
    public void upload(String path, InputStream content, long size, String contentType) {
        log.info("S3 upload (stream): path={}, size={}, contentType={}", path, size, contentType);
        try {
            byte[] bytes = content.readAllBytes();
            s3AsyncClient.putObject(
                    PutObjectRequest.builder().bucket(bucket).key(path).contentType(contentType).build(),
                    AsyncRequestBody.fromBytes(bytes)).join();
        } catch (IOException e) {
            log.error("S3 upload failed (stream read): path={}", path, e);
            throw new RuntimeException("Storage upload failed: " + path, e);
        } catch (Exception e) {
            log.error("S3 upload failed (stream): path={}", path, e);
            throw new RuntimeException("Storage upload failed: " + path, e);
        }
    }

    @Override
    public byte[] download(String path) {
        log.info("S3 download: {}", path);
        try {
            byte[] data = s3AsyncClient.getObject(
                    GetObjectRequest.builder().bucket(bucket).key(path).build(),
                    AsyncResponseTransformer.toBytes()).join().asByteArray();
            log.info("S3 downloaded: {} ({} bytes)", path, data.length);
            return data;
        } catch (Exception e) {
            log.error("S3 download failed: {}", path, e);
            throw new RuntimeException("Storage download failed: " + path, e);
        }
    }

    @Override
    public InputStream downloadStream(String path) {
        log.info("S3 download (stream): {}", path);
        byte[] data = download(path);
        log.info("S3 downloaded (stream): {}", path);
        return new java.io.ByteArrayInputStream(data);
    }

    @Override
    public void delete(String path) {
        log.info("S3 delete: {}", path);
        try {
            s3AsyncClient.deleteObject(
                    DeleteObjectRequest.builder().bucket(bucket).key(path).build()).join();
        } catch (Exception e) {
            log.error("S3 delete failed: {}", path, e);
            throw new RuntimeException("Storage delete failed: " + path, e);
        }
    }

    @Override
    public boolean exists(String path) {
        try {
            s3AsyncClient.headObject(
                    HeadObjectRequest.builder().bucket(bucket).key(path).build()).join();
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (Exception e) {
            log.warn("S3 exists check failed: {}", path, e);
            return false;
        }
    }

    @Override
    public String getUrl(String path) {
        return String.format("%s/%s/%s", s3Client.serviceClientConfiguration().endpointOverride()
                .map(URI::toString)
                .orElse(""), bucket, path);
    }

    @Override
    public String getUrl(String path, long expirationSeconds) {
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(expirationSeconds))
                .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(path).build())
                .build();
        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }
}
