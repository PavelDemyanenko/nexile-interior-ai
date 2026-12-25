package com.designgen.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
@DisplayName("Access-token revocation (sign out everywhere / password reset)")
class SessionRevocationTest {

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> ops;

    private SessionRevocationService service;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(redis.opsForValue()).thenReturn(ops);
        service = new SessionRevocationService(redis, 3600);
    }

    private static Jwt jwt(String userId, Instant issuedAt) {
        return new Jwt("t", issuedAt, issuedAt.plusSeconds(3600), Map.of("alg", "RS256"), Map.of("sub", userId));
    }

    @Test
    @DisplayName("revoking stores a marker that outlives the longest access token")
    void revokeStoresMarkerWithTtl() {
        service.revokeAccessTokens("u1");

        verify(ops).set(eq("auth:sessions-valid-after:u1"), anyString(), eq(Duration.ofSeconds(3660)));
    }

    @Test
    @DisplayName("tokens issued before or at the marker are revoked, later ones are fine")
    void comparesIssuedAtWithMarker() {
        Instant marker = Instant.parse("2026-09-19T12:00:00Z");
        when(ops.get("auth:sessions-valid-after:u1")).thenReturn(String.valueOf(marker.getEpochSecond()));

        assertThat(service.isRevoked("u1", marker.minusSeconds(300))).isTrue();
        assertThat(service.isRevoked("u1", marker)).isTrue();
        assertThat(service.isRevoked("u1", marker.plusSeconds(1))).isFalse();
    }

    @Test
    @DisplayName("a user with no marker is never revoked")
    void noMarker() {
        when(ops.get(any())).thenReturn(null);

        assertThat(service.isRevoked("u2", Instant.now())).isFalse();
    }

    @Test
    @DisplayName("Redis failure fails open instead of locking everyone out")
    void redisDownFailsOpen() {
        when(ops.get(any())).thenThrow(new IllegalStateException("redis down"));

        assertThat(service.isRevoked("u1", Instant.now())).isFalse();
    }

    @Test
    @DisplayName("the validator rejects a revoked JWT and accepts a fresh one")
    void validatorUsesService() {
        Instant marker = Instant.parse("2026-09-19T12:00:00Z");
        when(ops.get("auth:sessions-valid-after:u1")).thenReturn(String.valueOf(marker.getEpochSecond()));
        SessionRevocationValidator validator = new SessionRevocationValidator(service);

        assertThat(validator.validate(jwt("u1", marker.minusSeconds(5))).hasErrors()).isTrue();
        assertThat(validator.validate(jwt("u1", marker.plusSeconds(5))).hasErrors()).isFalse();
    }
}
