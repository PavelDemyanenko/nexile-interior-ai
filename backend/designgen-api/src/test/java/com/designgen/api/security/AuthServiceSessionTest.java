package com.designgen.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.designgen.api.dto.response.AuthResponse;
import com.designgen.application.service.DeviceTokenService;
import com.designgen.application.service.NotificationService;
import com.designgen.application.service.RefreshTokenService;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.yandex.IdentityHubUserClient;
import com.designgen.shared.security.CurrentUserProvider;
import com.designgen.shared.security.TokenProvider;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService: session handling")
class AuthServiceSessionTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenProvider tokenProvider;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private CurrentUserProvider currentUserProvider;
    @Mock
    private SessionRevocationService sessionRevocationService;
    @Mock
    private DeviceTokenService deviceTokenService;
    @Mock
    private ObjectProvider<IdentityHubUserClient> identityHubProvider;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private EmailService emailService;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private AuthService authService;

    @Test
    @DisplayName("logout-all cuts off refresh tokens, access tokens and every push device")
    void logoutAllEndsEverything() {
        when(currentUserProvider.getCurrentUserId()).thenReturn("u1");
        when(refreshTokenService.revokeAllUserTokens("u1")).thenReturn(2);
        when(deviceTokenService.unregisterAllTokens("u1")).thenReturn(2);

        authService.logoutAll();

        verify(refreshTokenService).revokeAllUserTokens("u1");
        verify(sessionRevocationService).revokeAccessTokens("u1");
        verify(deviceTokenService).unregisterAllTokens("u1");
    }

    @Test
    @DisplayName("a password reset signs the account out everywhere")
    void passwordResetEndsAllSessions() {
        ValueOperations<String, String> ops = org.mockito.Mockito.mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.get("password-reset:tok")).thenReturn("u1");
        User user = User.builder().userId("u1").email("a@b.c").build();
        when(userRepository.findByUserId("u1")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewPassw0rd!")).thenReturn("hash");

        authService.confirmPasswordReset("tok", "NewPassw0rd!");

        verify(refreshTokenService).revokeAllUserTokens("u1");
        verify(sessionRevocationService).revokeAccessTokens("u1");
        verify(deviceTokenService).unregisterAllTokens("u1");
    }

    @Test
    @DisplayName("a guest session can be refreshed although guests have no user row")
    void guestRefreshDoesNotNeedAUserRow() {
        when(refreshTokenService.validateAndGetUserId("old")).thenReturn("guest-123");
        when(tokenProvider.validateRefreshToken("old")).thenReturn("old-id");
        when(tokenProvider.refreshAccessToken(eq("old"), eq("guest-123"), anyString(), any()))
                .thenReturn(new TokenProvider.TokenPair("access", "refresh", 3600, 604800));

        AuthResponse response = authService.refresh("old", new MockHttpServletRequest());

        assertThat(response.getUserId()).isEqualTo("guest-123");
        assertThat(response.getRoles()).containsExactly("GUEST");
        assertThat(response.getAccessToken()).isEqualTo("access");
        verify(userRepository, never()).findByUserId(anyString());
        verify(refreshTokenService).revokeToken("old-id");
    }
}
