package com.designgen.infrastructure.yandex;

import java.nio.file.Path;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lombok.extern.slf4j.Slf4j;
import yandex.cloud.sdk.auth.Auth;
import yandex.cloud.sdk.auth.IamToken;
import yandex.cloud.sdk.auth.provider.CredentialProvider;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "yandex.cloud.enabled", havingValue = "true", matchIfMissing = false)
public class YandexCloudAutoConfiguration {

    @Value("${yandex.cloud.sa-key-file:}")
    private String saKeyFilePath;

    @Bean
    @ConditionalOnMissingBean
    public CredentialProvider yandexCredentialProvider() {
        if (saKeyFilePath != null && !saKeyFilePath.isBlank()) {
            log.info("Yandex Cloud: using SA key file for authentication: {}", saKeyFilePath);
            return Auth.apiKeyBuilder()
                    .fromFile(Path.of(saKeyFilePath))
                    .withDefaultBackgroundUpdater()
                    .build();
        }
        log.info("Yandex Cloud: using Compute Engine metadata service for authentication");
        return Auth.computeEngineBuilder()
                .withDefaultBackgroundUpdater()
                .build();
    }

    @Bean
    @ConditionalOnMissingBean
    public IamTokenProvider iamTokenProvider(CredentialProvider credentialProvider) {
        return new SdkIamTokenProvider(credentialProvider);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "yandex.cloud.identity-hub.enabled", havingValue = "true", matchIfMissing = false)
    public IdentityHubUserClient identityHubUserClient(
            CredentialProvider credentialProvider,
            @Value("${yandex.cloud.identity-hub.user-pool-id:}") String userPoolId) {
        if (userPoolId == null || userPoolId.isBlank()) {
            throw new YandexCloudException("yandex.cloud.identity-hub.user-pool-id must be set when identity-hub is enabled");
        }
        log.info("Yandex Cloud: IdentityHubUserClient enabled, userPoolId={}", userPoolId);
        return new IdentityHubUserClient(credentialProvider, userPoolId);
    }

    @Slf4j
    private static class SdkIamTokenProvider implements IamTokenProvider {

        private final CredentialProvider delegate;
        private volatile IamToken cachedToken;

        public SdkIamTokenProvider(CredentialProvider delegate) {
            this.delegate = delegate;
        }

        private IamToken getOrUpdate() {
            IamToken token = cachedToken;
            if (token != null && Instant.now().isBefore(token.getUpdateAt())) {
                return token;
            }
            token = delegate.get();
            cachedToken = token;
            return token;
        }

        @Override
        public String getToken() {
            return getOrUpdate().getToken();
        }

        @Override
        public java.time.Instant getExpiresAt() {
            return getOrUpdate().getExpiresAt();
        }

        @Override
        public void refresh() {
            try {
                cachedToken = null;
                delegate.get();
                log.debug("IAM token refresh requested");
            } catch (Exception e) {
                log.error("Failed to refresh IAM token", e);
                throw new YandexCloudException("Failed to obtain IAM token", e);
            }
        }
    }
}
