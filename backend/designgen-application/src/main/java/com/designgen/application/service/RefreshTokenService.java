package com.designgen.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.RefreshToken;
import com.designgen.domain.repository.RefreshTokenRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.TokenProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenProvider tokenProvider;

    @Transactional
    public void saveRefreshToken(String userId, String refreshToken, String ipAddress, String userAgent) {
        String tokenId = tokenProvider.validateRefreshToken(refreshToken);
        if (tokenId == null) {
            throw new BusinessException("Invalid refresh token", ErrorCodes.INVALID_TOKEN);
        }

        String tokenHash = hashToken(refreshToken);

        RefreshToken entity = RefreshToken.builder()
                .tokenId(tokenId)
                .userId(userId)
                .tokenHash(tokenHash)
                .expiresAt(Instant.now().plusSeconds(tokenProvider.getRefreshTokenExpirationSeconds()))
                .revoked(false)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .build();

        refreshTokenRepository.save(entity);
    }

    public String validateAndGetUserId(String refreshToken) {
        String tokenId = tokenProvider.validateRefreshToken(refreshToken);
        if (tokenId == null) {
            return null;
        }

        RefreshToken entity = refreshTokenRepository.findByTokenId(tokenId).orElse(null);
        if (entity == null) {
            log.warn("Refresh token not found in DB: {}", tokenId);
            return null;
        }

        if (Boolean.TRUE.equals(entity.getRevoked())) {
            log.warn("Refresh token revoked: {}", tokenId);
            return null;
        }

        if (entity.getExpiresAt().isBefore(Instant.now())) {
            log.warn("Refresh token expired: {}", tokenId);
            return null;
        }

        String providedHash = hashToken(refreshToken);
        if (!providedHash.equals(entity.getTokenHash())) {
            log.warn("Refresh token hash mismatch: {}", tokenId);
            return null;
        }

        return entity.getUserId();
    }

    @Transactional
    public void revokeToken(String tokenId) {
        refreshTokenRepository.findByTokenId(tokenId).ifPresent(entity -> {
            entity.setRevoked(true);
            entity.setRevokedAt(Instant.now());
            entity.setRevokedReason("LOGOUT_SINGLE");
            refreshTokenRepository.save(entity);
        });
    }

    @Transactional
    public int revokeAllUserTokens(String userId) {
        return refreshTokenRepository.revokeAllByUserId(userId, Instant.now(), "LOGOUT_ALL");
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        int deleted = refreshTokenRepository.deleteExpired(Instant.now());
        if (deleted > 0) {
            log.info("Cleaned up {} expired refresh tokens", deleted);
        }
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
