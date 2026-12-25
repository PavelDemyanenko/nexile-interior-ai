package com.designgen.api.security;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.designgen.api.dto.request.LoginRequest;
import com.designgen.api.dto.request.RegisterRequest;
import com.designgen.api.dto.response.AuthResponse;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.yandex.IdentityHubUserClient;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;
import com.designgen.shared.security.TokenProvider;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Set<String> DEFAULT_ROLES = Set.of("USER");
    private static final Set<String> GUEST_ROLES = Set.of("GUEST");
    private static final String GUEST_ID_PREFIX = "guest-";
    private static final String GUEST_EMAIL = "guest@designgen.local";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenProvider tokenProvider;
    private final com.designgen.application.service.RefreshTokenService refreshTokenService;
    private final CurrentUserProvider currentUserProvider;
    private final SessionRevocationService sessionRevocationService;
    private final com.designgen.application.service.DeviceTokenService deviceTokenService;

    private final ObjectProvider<IdentityHubUserClient> identityHubUserClientProvider;
    private final StringRedisTemplate redisTemplate;
    private final EmailService emailService;
    private final com.designgen.application.service.NotificationService notificationService;

    @Value("${security.password-reset.ttl-minutes:30}")
    private long passwordResetTtlMinutes;

    @Value("${email.postbox.app-base-url:http://localhost:8080}")
    private String appBaseUrl;

    /** Where the reset page lives (the website), when that is not the API host; blank = same as {@code appBaseUrl}. */
    @Value("${security.password-reset.base-url:}")
    private String passwordResetBaseUrl;

    @Value("${manual.free-generation.enabled:false}")
    private boolean freeManualGenerationEnabled;

    private static final String PASSWORD_RESET_KEY_PREFIX = "password-reset:";

    @Transactional
    public AuthResponse register(RegisterRequest request, HttpServletRequest httpRequest) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException("Email already registered", ErrorCodes.AUTHENTICATION_FAILED);
        }

        User user = User.builder()
                .userId(UUID.randomUUID().toString())
                .email(request.getEmail())
                .username(request.getUsername())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .roles(new HashSet<>(DEFAULT_ROLES))
                .active(true)
                .emailVerified(false)
                .emailNotificationsEnabled(true)
                .marketingEmailsEnabled(false)
                .build();

        User saved = userRepository.save(user);
        log.info("User registered: userId={}, email={}", saved.getUserId(), saved.getEmail());

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                syncWithIdentityHub(saved);
                sendWelcomeEmail(saved);
                notifyFreeManualGenerationOffer(saved);
            }
        });

        return generateAuthResponse(saved, httpRequest);
    }

    /**
     * Guest sessions never reach {@code register()} (they don't create an
     * {@code app_user} row at all - see {@code guestLogin()}), so this only ever
     * fires for a real signup, which is also the only case where the feature's
     * fallback notification channel (email) is guaranteed to reach someone.
     */
    private void notifyFreeManualGenerationOffer(User user) {
        if (!freeManualGenerationEnabled) {
            return;
        }
        try {
            // "OFFER_MANUAL_GEN", not the longer "OFFER_FREE_MANUAL_GENERATION" -
            // AppNotification.type is VARCHAR(20); confirmed live that overflowing
            // it throws (caught here) rather than truncating silently. Still
            // contains "OFFER", which is all the mobile client's classification
            // (resolveNotificationUiConfig) matches on.
            notificationService.createNotification(
                    user.getUserId(), null, "OFFER_MANUAL_GEN",
                    "Подарок для вас",
                    "Вам доступна одна бесплатная генерация дизайна — обычно занимает дольше, чем обычная",
                    null);
        } catch (Exception e) {
            log.warn("Failed to create free-manual-generation offer notification: userId={}, error={}",
                    user.getUserId(), e.getMessage());
        }
    }

    private void syncWithIdentityHub(User user) {
        IdentityHubUserClient identityHubUserClient = identityHubUserClientProvider.getIfAvailable();
        if (identityHubUserClient == null) {
            return;
        }
        try {
            IdentityHubUserClient.IdentityHubUser ihUser = identityHubUserClient.createUser(
                    user.getEmail(), user.getFirstName(), user.getLastName());
            user.setIdentityHubUserId(ihUser.id());
            userRepository.updateIdentityHubUserId(user.getUserId(), ihUser.id());
            log.info("User synced to Identity Hub: userId={}, identityHubUserId={}",
                    user.getUserId(), ihUser.id());
        } catch (Exception e) {
            log.warn("Failed to sync user to Identity Hub (local registration succeeded): userId={}, error={}",
                    user.getUserId(), e.getMessage());
        }
    }

    private void sendWelcomeEmail(User user) {
        try {
            String greetingName = user.getFirstName() != null && !user.getFirstName().isBlank()
                    ? user.getFirstName()
                    : user.getUsername();
            emailService.sendWelcomeEmail(user.getEmail(), greetingName);
        } catch (Exception e) {
            log.warn("Failed to send welcome email: userId={}, email={}, error={}",
                    user.getUserId(), user.getEmail(), e.getMessage());
        }
    }

    @Transactional
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BusinessException("Invalid email or password", ErrorCodes.AUTHENTICATION_FAILED));

        if (!user.getActive()) {
            throw new BusinessException("Account is deactivated", ErrorCodes.AUTHENTICATION_FAILED);
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BusinessException("Invalid email or password", ErrorCodes.AUTHENTICATION_FAILED);
        }

        user.updateLastLogin();
        userRepository.save(user);
        log.info("User logged in: userId={}, email={}", user.getUserId(), user.getEmail());

        return generateAuthResponse(user, httpRequest);
    }

    @Transactional
    public AuthResponse refresh(String refreshToken, HttpServletRequest httpRequest) {
        String userId = refreshTokenService.validateAndGetUserId(refreshToken);
        if (userId == null) {
            throw new BusinessException("Invalid or expired refresh token", ErrorCodes.INVALID_TOKEN);
        }

        if (userId.startsWith(GUEST_ID_PREFIX)) {
            return refreshGuest(userId, refreshToken, httpRequest);
        }

        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("User not found", ErrorCodes.USER_NOT_FOUND));

        if (!user.getActive()) {
            throw new BusinessException("Account is deactivated", ErrorCodes.AUTHENTICATION_FAILED);
        }

        String oldTokenId = tokenProvider.validateRefreshToken(refreshToken);
        TokenProvider.TokenPair newTokens = tokenProvider.refreshAccessToken(
                refreshToken, user.getUserId(), user.getEmail(), List.copyOf(user.getRoles()));

        refreshTokenService.saveRefreshToken(user.getUserId(), newTokens.refreshToken(),
                getClientIp(httpRequest), httpRequest.getHeader("User-Agent"));

        if (oldTokenId != null) {
            refreshTokenService.revokeToken(oldTokenId);
        }

        return buildAuthResponse(newTokens, user);
    }

    /** Guests have no {@code app_user} row (see {@link #guestLogin}), so they are refreshed from the token alone. */
    private AuthResponse refreshGuest(String guestUserId, String refreshToken, HttpServletRequest httpRequest) {
        String oldTokenId = tokenProvider.validateRefreshToken(refreshToken);
        TokenProvider.TokenPair newTokens = tokenProvider.refreshAccessToken(
                refreshToken, guestUserId, GUEST_EMAIL, List.copyOf(GUEST_ROLES));

        refreshTokenService.saveRefreshToken(guestUserId, newTokens.refreshToken(),
                getClientIp(httpRequest), httpRequest.getHeader("User-Agent"));
        if (oldTokenId != null) {
            refreshTokenService.revokeToken(oldTokenId);
        }
        return AuthResponse.builder()
                .accessToken(newTokens.accessToken())
                .refreshToken(newTokens.refreshToken())
                .tokenType("Bearer")
                .expiresInSeconds(newTokens.expiresInSeconds())
                .userId(guestUserId)
                .email(GUEST_EMAIL)
                .username("Guest")
                .roles(List.of("GUEST"))
                .build();
    }

    public void logout(String refreshToken) {
        String tokenId = tokenProvider.validateRefreshToken(refreshToken);
        if (tokenId != null) {
            refreshTokenService.revokeToken(tokenId);
            log.info("Refresh token revoked: {}", tokenId);
        }
    }

    public void logoutAll() {
        String userId = currentUserProvider.getCurrentUserId();
        endAllSessions(userId, "LOGOUT_ALL");
    }

    /**
     * In-app account deletion (provider store-listing requirement). Deactivates the account and ends
     * every session immediately - the user can no longer log in, and no device keeps a working
     * session - but the row itself (and the user's generations/photos) is only anonymized/removed by
     * the nightly {@code AccountDeletionLifecycle} job, within the window promised by the privacy
     * policy. Idempotent: calling this again while a deletion is already pending is a no-op, so a
     * retried request from the client can't fail or double-log.
     *
     * <p>The email/username are freed up front (not left for the nightly job) so the person can
     * register again right away with the same email instead of it being permanently stuck - found via
     * live cloud testing 2026-10-04, where {@code existsByEmail} in {@link #register} kept matching
     * the deactivated row for the full 30-day grace window. {@code AccountDeletionLifecycle#anonymize}
     * re-sets the same placeholder later, which is a harmless no-op by then.
     */
    @Transactional
    public void deleteAccount() {
        String userId = currentUserProvider.getCurrentUserId();
        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("User not found", ErrorCodes.USER_NOT_FOUND));

        if (user.getDeletionRequestedAt() != null) {
            log.info("Account deletion already pending: userId={}", userId);
            return;
        }

        user.setDeletionRequestedAt(LocalDateTime.now());
        user.setEmail("deleted-" + userId + "@deleted.local");
        user.setUsername("deleted-" + userId);
        user.deactivate();
        userRepository.save(user);
        endAllSessions(userId, "ACCOUNT_DELETION");

        log.info("Account deletion requested: userId={}", userId);
    }

    /**
     * Cuts off every session of the user: refresh tokens, already-issued access tokens (see
     * {@link SessionRevocationService}) and all registered push devices, so nothing on a device
     * that was signed out keeps working or receiving notifications.
     */
    private void endAllSessions(String userId, String reason) {
        int revoked = refreshTokenService.revokeAllUserTokens(userId);
        sessionRevocationService.revokeAccessTokens(userId);
        int devices = deviceTokenService.unregisterAllTokens(userId);
        log.info("Ended all sessions for user {} ({}): {} refresh tokens, {} push devices",
                userId, reason, revoked, devices);
    }

    private AuthResponse generateAuthResponse(User user, HttpServletRequest httpRequest) {
        TokenProvider.TokenPair tokens = tokenProvider.generateTokenPair(
                user.getUserId(), user.getEmail(), List.copyOf(user.getRoles()));

        refreshTokenService.saveRefreshToken(
                user.getUserId(), tokens.refreshToken(),
                getClientIp(httpRequest), httpRequest.getHeader("User-Agent"));

        return buildAuthResponse(tokens, user);
    }

    private AuthResponse buildAuthResponse(TokenProvider.TokenPair tokens, User user) {
        return AuthResponse.builder()
                .accessToken(tokens.accessToken())
                .refreshToken(tokens.refreshToken())
                .tokenType("Bearer")
                .expiresInSeconds(tokens.expiresInSeconds())
                .userId(user.getUserId())
                .email(user.getEmail())
                .username(user.getUsername())
                .roles(user.getRoles().stream().toList())
                .build();
    }

    private String getClientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    @Transactional
    public AuthResponse guestLogin(HttpServletRequest httpRequest) {
        String guestUserId = GUEST_ID_PREFIX + UUID.randomUUID();
        log.info("Guest login: generated guestUserId={}", guestUserId);

        TokenProvider.TokenPair tokens = tokenProvider.generateTokenPair(
                guestUserId, "guest@designgen.local", List.copyOf(GUEST_ROLES));

        refreshTokenService.saveRefreshToken(
                guestUserId, tokens.refreshToken(),
                getClientIp(httpRequest), httpRequest.getHeader("User-Agent"));

        return AuthResponse.builder()
                .accessToken(tokens.accessToken())
                .refreshToken(tokens.refreshToken())
                .tokenType("Bearer")
                .expiresInSeconds(tokens.expiresInSeconds())
                .userId(guestUserId)
                .email("guest@designgen.local")
                .username("Guest")
                .roles(List.of("GUEST"))
                .build();
    }

    @Transactional
    public void requestPasswordReset(String email) {
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            log.info("Password reset requested for unknown email: {}", email);
            return;
        }

        String resetToken = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(
                PASSWORD_RESET_KEY_PREFIX + resetToken,
                user.getUserId(),
                passwordResetTtlMinutes,
                TimeUnit.MINUTES);

        String resetLink = buildPasswordResetLink(user, resetToken);
        try {
            emailService.sendPasswordResetEmail(user.getEmail(), resetLink);
        } catch (Exception e) {
            log.warn("Failed to send password reset email: userId={}, email={}, error={}",
                    user.getUserId(), user.getEmail(), e.getMessage());
        }

        log.info("Password reset token generated: userId={}, email={}", user.getUserId(), email);
    }

    private String buildPasswordResetLink(User user, String resetToken) {
        String base = passwordResetBaseUrl == null || passwordResetBaseUrl.isBlank() ? appBaseUrl : passwordResetBaseUrl;
        return base.replaceAll("/+$", "")
                + "/password-reset?token=" + resetToken;
    }

    @Transactional
    public void confirmPasswordReset(String resetToken, String newPassword) {
        String key = PASSWORD_RESET_KEY_PREFIX + resetToken;
        String userId = redisTemplate.opsForValue().get(key);

        if (userId == null) {
            throw new BusinessException("Invalid or expired reset token", ErrorCodes.INVALID_TOKEN);
        }

        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("User not found", ErrorCodes.USER_NOT_FOUND));

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        redisTemplate.delete(key);
        // A reset is how a user recovers a compromised account - whoever held the old password
        // must not stay signed in.
        endAllSessions(userId, "PASSWORD_RESET");

        log.info("Password reset completed: userId={}", userId);
    }
}
