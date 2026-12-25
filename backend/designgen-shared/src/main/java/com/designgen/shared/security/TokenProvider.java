package com.designgen.shared.security;

import java.util.List;

public interface TokenProvider {

    TokenPair generateTokenPair(String userId, String email, List<String> roles);

    String validateRefreshToken(String token);

    TokenPair refreshAccessToken(String refreshToken, String userId, String email, List<String> roles);

    long getRefreshTokenExpirationSeconds();

    long getAccessTokenExpirationSeconds();

    record TokenPair(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            long refreshExpiresInSeconds) {
    }
}
