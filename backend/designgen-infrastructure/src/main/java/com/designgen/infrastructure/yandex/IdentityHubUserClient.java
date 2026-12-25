package com.designgen.infrastructure.yandex;

import java.security.SecureRandom;
import java.time.Duration;

import com.google.protobuf.BoolValue;
import com.google.protobuf.InvalidProtocolBufferException;

import lombok.extern.slf4j.Slf4j;
import yandex.cloud.api.operation.OperationOuterClass.Operation;
import yandex.cloud.api.operation.OperationServiceGrpc;
import yandex.cloud.api.organizationmanager.v1.idp.UserOuterClass.User;
import yandex.cloud.api.organizationmanager.v1.idp.UserServiceGrpc;
import yandex.cloud.api.organizationmanager.v1.idp.UserServiceOuterClass.CreateUserRequest;
import yandex.cloud.api.organizationmanager.v1.idp.UserServiceOuterClass.CreateUserRequest.Builder;
import yandex.cloud.api.organizationmanager.v1.idp.UserServiceOuterClass.GetUserRequest;
import yandex.cloud.api.organizationmanager.v1.idp.UserServiceOuterClass.PasswordSpec;
import yandex.cloud.sdk.ServiceFactory;
import yandex.cloud.sdk.auth.provider.CredentialProvider;
import yandex.cloud.sdk.utils.OperationTimeoutException;
import yandex.cloud.sdk.utils.OperationUtils;

@Slf4j
public class IdentityHubUserClient {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PASSWORD_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration OPERATION_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration OPERATION_POLL_INTERVAL = Duration.ofSeconds(2);

    private final UserServiceGrpc.UserServiceBlockingStub userStub;
    private final OperationServiceGrpc.OperationServiceBlockingStub operationStub;
    private final String userPoolId;

    public IdentityHubUserClient(CredentialProvider credentialProvider, String userPoolId) {
        ServiceFactory serviceFactory = ServiceFactory.builder()
                .credentialProvider(credentialProvider)
                .requestTimeout(REQUEST_TIMEOUT)
                .build();
        this.userStub = serviceFactory.create(
                UserServiceGrpc.UserServiceBlockingStub.class,
                UserServiceGrpc::newBlockingStub);
        this.operationStub = serviceFactory.create(
                OperationServiceGrpc.OperationServiceBlockingStub.class,
                OperationServiceGrpc::newBlockingStub);
        this.userPoolId = userPoolId;
    }

    public IdentityHubUser createUser(String email, String givenName, String familyName) {
        log.info("Creating Identity Hub user: email={}, userPoolId={}", email, userPoolId);
        try {
            Builder requestBuilder = CreateUserRequest.newBuilder()
                    .setUserpoolId(userPoolId)
                    .setUsername(email)
                    .setEmail(email)
                    .setPasswordSpec(PasswordSpec.newBuilder()
                            .setPassword(generateRandomPassword())
                            .build())
                    .setIsActive(BoolValue.of(true));

            if (givenName != null && !givenName.isBlank()) {
                requestBuilder.setGivenName(givenName);
            }
            if (familyName != null && !familyName.isBlank()) {
                requestBuilder.setFamilyName(familyName);
            }

            Operation operation = userStub.create(requestBuilder.build());
            operation = OperationUtils.wait(operationStub, operation, OPERATION_TIMEOUT, OPERATION_POLL_INTERVAL);

            if (operation.hasError()) {
                log.error("Identity Hub user creation failed: email={}, error={}",
                        email, operation.getError().getMessage());
                throw new YandexCloudException("Identity Hub user creation failed: " + operation.getError().getMessage());
            }

            User user = operation.getResponse().unpack(User.class);
            log.info("Identity Hub user created: email={}, userId={}, status={}",
                    email, user.getId(), user.getStatus());
            return new IdentityHubUser(user.getId(), user.getUserpoolId(), user.getEmail(),
                    user.getUsername(), user.getGivenName(), user.getFamilyName(),
                    user.getStatus().name());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new YandexCloudException("Interrupted while creating Identity Hub user: " + email, e);
        } catch (OperationTimeoutException e) {
            log.error("Timed out creating Identity Hub user: email={}, operationId={}", email, e.getMessage());
            throw new YandexCloudException("Timed out creating Identity Hub user: " + email, e);
        } catch (InvalidProtocolBufferException e) {
            log.error("Failed to unpack Identity Hub user response: {}", email, e);
            throw new YandexCloudException("Failed to unpack Identity Hub user response: " + email, e);
        } catch (Exception e) {
            if (e instanceof YandexCloudException) {
                throw e;
            }
            log.error("Failed to create Identity Hub user: {}", email, e);
            throw new YandexCloudException("Failed to create Identity Hub user: " + email, e);
        }
    }

    public IdentityHubUser getUser(String userId) {
        log.debug("Fetching Identity Hub user: userId={}", userId);
        try {
            User user = userStub.get(GetUserRequest.newBuilder()
                    .setUserId(userId)
                    .build());
            return new IdentityHubUser(user.getId(), user.getUserpoolId(), user.getEmail(),
                    user.getUsername(), user.getGivenName(), user.getFamilyName(),
                    user.getStatus().name());
        } catch (Exception e) {
            log.error("Failed to fetch Identity Hub user: {}", userId, e);
            throw new YandexCloudException("Failed to fetch Identity Hub user: " + userId, e);
        }
    }

    private static String generateRandomPassword() {
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < 32; i++) {
            sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    public record IdentityHubUser(
            String id,
            String userPoolId,
            String email,
            String username,
            String givenName,
            String familyName,
            String status
    ) {}
}
