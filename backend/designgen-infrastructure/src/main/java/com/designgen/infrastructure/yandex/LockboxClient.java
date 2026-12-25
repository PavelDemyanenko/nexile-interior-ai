package com.designgen.infrastructure.yandex;

import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import yandex.cloud.api.lockbox.v1.PayloadOuterClass;
import yandex.cloud.api.lockbox.v1.PayloadServiceGrpc;
import yandex.cloud.api.lockbox.v1.PayloadServiceOuterClass.GetPayloadRequest;
import yandex.cloud.sdk.ServiceFactory;
import yandex.cloud.sdk.auth.provider.CredentialProvider;

@Slf4j
public class LockboxClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final PayloadServiceGrpc.PayloadServiceBlockingStub payloadStub;
    private final ServiceFactory serviceFactory;

    public LockboxClient(CredentialProvider credentialProvider) {
        this.serviceFactory = ServiceFactory.builder()
                .credentialProvider(credentialProvider)
                .requestTimeout(REQUEST_TIMEOUT)
                .build();
        this.payloadStub = serviceFactory.create(
                PayloadServiceGrpc.PayloadServiceBlockingStub.class,
                PayloadServiceGrpc::newBlockingStub);
    }

    public Map<String, String> getSecretEntries(String secretId) {
        return getSecretEntries(secretId, null);
    }

    public Map<String, String> getSecretEntries(String secretId, String versionId) {
        log.debug("Fetching Lockbox secret: secretId={}, versionId={}", secretId, versionId);
        try {
            GetPayloadRequest.Builder reqBuilder = GetPayloadRequest.newBuilder()
                    .setSecretId(secretId);
            if (versionId != null && !versionId.isBlank()) {
                reqBuilder.setVersionId(versionId);
            }

            PayloadOuterClass.Payload payload = payloadStub.get(reqBuilder.build());

            Map<String, String> entries = new HashMap<>();
            for (PayloadOuterClass.Payload.Entry entry : payload.getEntriesList()) {
                String key = entry.getKey();
                String value;
                if (entry.hasTextValue()) {
                    value = entry.getTextValue();
                } else if (entry.hasBinaryValue()) {
                    value = Base64.getEncoder().encodeToString(entry.getBinaryValue().toByteArray());
                } else {
                    value = null;
                }
                entries.put(key, value);
            }
            log.debug("Lockbox secret fetched: {} entries, versionId={}", entries.size(), payload.getVersionId());
            return entries;
        } catch (Exception e) {
            log.error("Failed to fetch Lockbox secret: {}", secretId, e);
            throw new YandexCloudException("Failed to fetch secret from Lockbox: " + secretId, e);
        }
    }

    public String getSecretValue(String secretId, String key) {
        Map<String, String> entries = getSecretEntries(secretId);
        String value = entries.get(key);
        if (value == null) {
            throw new YandexCloudException("Secret key '" + key + "' not found in Lockbox secret: " + secretId);
        }
        return value;
    }
}
