package com.designgen.infrastructure.yandex;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import lombok.extern.slf4j.Slf4j;
import yandex.cloud.sdk.auth.Auth;
import yandex.cloud.sdk.auth.provider.CredentialProvider;

@Slf4j
public class LockboxEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String PROPERTY_SOURCE_NAME = "lockboxSecrets";
    private static final String LOCKBOX_ENABLED = "yandex.cloud.lockbox.enabled";
    private static final String SA_KEY_FILE = "yandex.cloud.sa-key-file";
    private static final String SECRET_IDS_PROP = "yandex.cloud.lockbox.secret-ids";
    private static final String SECRET_PREFIX = "yandex.cloud.lockbox.secrets.";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty(LOCKBOX_ENABLED, Boolean.class, false)) {
            return;
        }

        String secretIdsRaw = environment.getProperty(SECRET_IDS_PROP, "");
        if (secretIdsRaw == null || secretIdsRaw.isBlank()) {
            log.info("Lockbox EnvironmentPostProcessor: no secrets configured ({} is empty)", SECRET_IDS_PROP);
            return;
        }

        log.info("Lockbox EnvironmentPostProcessor: loading secrets from Lockbox");

        CredentialProvider credentialProvider = createCredentialProvider(environment);

        LockboxClient lockboxClient = new LockboxClient(credentialProvider);

        Map<String, Object> secrets = new HashMap<>();

        String[] secretIds = secretIdsRaw.split(",");
        for (String secretId : secretIds) {
            String id = secretId.trim();
            if (id.isEmpty()) continue;

            try {
                Map<String, String> entries = lockboxClient.getSecretEntries(id);
                for (Map.Entry<String, String> entry : entries.entrySet()) {
                    String propKey = SECRET_PREFIX + id + "." + entry.getKey();
                    secrets.put(propKey, entry.getValue());
                    log.debug("Lockbox secret loaded: {} from secret {}", entry.getKey(), id);
                }
            } catch (Exception e) {
                log.error("Failed to load Lockbox secret: {}", id, e);
                throw new YandexCloudException("Failed to load Lockbox secret: " + id, e);
            }
        }

        log.info("Lockbox EnvironmentPostProcessor: loaded {} secret entries from {} secrets",
                secrets.size(), secretIds.length);

        environment.getPropertySources().addFirst(
                new MapPropertySource(PROPERTY_SOURCE_NAME, secrets));
    }

    private CredentialProvider createCredentialProvider(ConfigurableEnvironment environment) {
        String saKeyFile = environment.getProperty(SA_KEY_FILE, "");
        if (saKeyFile != null && !saKeyFile.isBlank()) {
            log.info("Lockbox EnvironmentPostProcessor: using SA key file: {}", saKeyFile);
            return Auth.apiKeyBuilder()
                    .fromFile(Path.of(saKeyFile))
                    .withDefaultBackgroundUpdater()
                    .build();
        }
        log.info("Lockbox EnvironmentPostProcessor: using Compute Engine metadata service");
        return Auth.computeEngineBuilder()
                .withDefaultBackgroundUpdater()
                .build();
    }
}
