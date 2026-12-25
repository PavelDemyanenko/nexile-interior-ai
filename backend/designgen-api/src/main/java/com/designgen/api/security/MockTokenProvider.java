package com.designgen.api.security;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.designgen.shared.security.TokenProvider;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@ConditionalOnProperty(name = "security.enabled", havingValue = "false")
public class MockTokenProvider implements TokenProvider {

    @Value("${security.jwt.access-token-expiration:3600}")
    private long accessExpiration;

    @Value("${security.jwt.refresh-token-expiration:604800}")
    private long refreshExpiration;

    @Override
    public TokenPair generateTokenPair(String userId, String email, List<String> roles) {
        return new TokenPair(
                "mock-access-" + UUID.randomUUID(),
                "mock-refresh-" + UUID.randomUUID(),
                accessExpiration,
                refreshExpiration);
    }

    @Override
    public String validateRefreshToken(String token) {
        if (token != null && token.startsWith("mock-refresh-")) {
            return token.substring("mock-refresh-".length());
        }
        return null;
    }

    @Override
    public TokenPair refreshAccessToken(String refreshToken, String userId, String email, List<String> roles) {
        return generateTokenPair(userId, email, roles);
    }

    @Override
    public long getRefreshTokenExpirationSeconds() {
        return refreshExpiration;
    }

    @Override
    public long getAccessTokenExpirationSeconds() {
        return accessExpiration;
    }
}
