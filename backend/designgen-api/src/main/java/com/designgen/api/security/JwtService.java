package com.designgen.api.security;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.designgen.shared.security.TokenProvider;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@ConditionalOnProperty(name = "security.enabled", havingValue = "true", matchIfMissing = true)
public class JwtService implements TokenProvider {

    private static final String ISSUER = "designgen";
    private static final String ROLES_CLAIM = "roles";
    private static final String EMAIL_CLAIM = "email";
    private static final String TOKEN_TYPE_CLAIM = "type";
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final JwtKeyProvider keyProvider;
    private final long accessTokenExpirationSeconds;
    private final long refreshTokenExpirationSeconds;

    public JwtService(
            JwtKeyProvider keyProvider,
            @Value("${security.jwt.access-token-expiration:3600}") long accessTokenExpiration,
            @Value("${security.jwt.refresh-token-expiration:604800}") long refreshTokenExpiration) {
        this.keyProvider = keyProvider;
        this.accessTokenExpirationSeconds = accessTokenExpiration;
        this.refreshTokenExpirationSeconds = refreshTokenExpiration;
    }

    @Override
    public long getAccessTokenExpirationSeconds() {
        return accessTokenExpirationSeconds;
    }

    @Override
    public long getRefreshTokenExpirationSeconds() {
        return refreshTokenExpirationSeconds;
    }

    @Override
    public TokenPair generateTokenPair(String userId, String email, List<String> roles) {
        String accessToken = generateToken(userId, email, roles, TYPE_ACCESS, accessTokenExpirationSeconds);
        String refreshToken = generateToken(userId, email, List.of(), TYPE_REFRESH, refreshTokenExpirationSeconds);
        return new TokenPair(accessToken, refreshToken, accessTokenExpirationSeconds, refreshTokenExpirationSeconds);
    }

    @Override
    public String validateRefreshToken(String token) {
        try {
            JWTClaimsSet claims = parseToken(token);
            String type = claims.getStringClaim(TOKEN_TYPE_CLAIM);
            if (!TYPE_REFRESH.equals(type)) {
                log.warn("Expected refresh token, got type: {}", type);
                return null;
            }
            if (isExpired(claims)) {
                return null;
            }
            return claims.getJWTID();
        } catch (Exception e) {
            log.warn("Refresh token validation failed: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public TokenPair refreshAccessToken(String refreshToken, String userId, String email, List<String> roles) {
        String newAccessToken = generateToken(userId, email, roles, TYPE_ACCESS, accessTokenExpirationSeconds);
        String newRefreshToken = generateToken(userId, email, List.of(), TYPE_REFRESH, refreshTokenExpirationSeconds);
        return new TokenPair(newAccessToken, newRefreshToken, accessTokenExpirationSeconds, refreshTokenExpirationSeconds);
    }

    private String generateToken(String userId, String email, List<String> roles, String tokenType, long expirationSeconds) {
        try {
            Instant now = Instant.now();
            Instant expiration = now.plusSeconds(expirationSeconds);

            JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject(userId)
                    .audience(ISSUER)
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(expiration))
                    .claim(EMAIL_CLAIM, email)
                    .claim(ROLES_CLAIM, List.copyOf(roles))
                    .claim(TOKEN_TYPE_CLAIM, tokenType)
                    .build();

            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(keyProvider.getKeyId())
                    .build();
            JWSObject jwsObject = new JWSObject(header, new Payload(claimsSet.toJSONObject()));
            jwsObject.sign(new RSASSASigner(keyProvider.getPrivateKey()));

            return jwsObject.serialize();
        } catch (JOSEException e) {
            log.error("Failed to generate JWT token for user: {}", userId, e);
            throw new IllegalStateException("Failed to generate token", e);
        }
    }

    private JWTClaimsSet parseToken(String token) {
        try {
            JWSObject jwsObject = JWSObject.parse(token);
            if (!jwsObject.verify(new RSASSAVerifier(keyProvider.getPublicKey()))) {
                throw new InvalidTokenException("Invalid token signature");
            }
            return JWTClaimsSet.parse(jwsObject.getPayload().toJSONObject());
        } catch (InvalidTokenException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Failed to parse JWT token: {}", e.getMessage());
            throw new InvalidTokenException("Invalid or expired token", e);
        }
    }

    private boolean isExpired(JWTClaimsSet claims) {
        Date expiration = claims.getExpirationTime();
        return expiration == null || expiration.before(Date.from(Instant.now()));
    }
}
