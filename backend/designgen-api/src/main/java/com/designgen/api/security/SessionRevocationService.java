package com.designgen.api.security;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * Immediate revocation of already-issued access tokens. JWTs are stateless, so "log out
 * everywhere" / "password reset" can only cut off refresh tokens on their own - an access token
 * would keep working until it expires. This stores, per user, the moment before which every
 * access token is considered revoked; {@link SessionRevocationValidator} checks the token's
 * {@code iat} against it on every request (and WebSocket handshake).
 *
 * <p>The marker only needs to outlive the longest-lived access token, so it expires with them.
 * Redis being unavailable fails open (logged) - a Redis blip must not lock every user out.
 */
@Slf4j
@Service
public class SessionRevocationService {

    private static final String KEY_PREFIX = "auth:sessions-valid-after:";

    private final StringRedisTemplate redisTemplate;
    private final Duration markerTtl;

    public SessionRevocationService(
            StringRedisTemplate redisTemplate,
            @Value("${security.jwt.access-token-expiration:3600}") long accessTokenExpirationSeconds) {
        this.redisTemplate = redisTemplate;
        this.markerTtl = Duration.ofSeconds(accessTokenExpirationSeconds + 60);
    }

    /** Revokes every access token issued to {@code userId} up to and including this second. */
    public void revokeAccessTokens(String userId) {
        redisTemplate.opsForValue().set(
                KEY_PREFIX + userId, String.valueOf(Instant.now().getEpochSecond()), markerTtl);
    }

    /** True if a token for {@code userId} issued at {@code issuedAt} was revoked. */
    public boolean isRevoked(String userId, Instant issuedAt) {
        if (userId == null || issuedAt == null) {
            return false;
        }
        try {
            String marker = redisTemplate.opsForValue().get(KEY_PREFIX + userId);
            return marker != null && issuedAt.getEpochSecond() <= Long.parseLong(marker);
        } catch (RuntimeException e) {
            log.warn("Session revocation check failed for user {} (allowing): {}", userId, e.getMessage());
            return false;
        }
    }
}
