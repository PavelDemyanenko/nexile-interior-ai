package com.designgen.api.security;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class DefaultJwtKeyProvider implements JwtKeyProvider {

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;
    private final String keyId;

    public DefaultJwtKeyProvider(
            @Value("${security.jwt.private-key-file:}") String privateKeyFile,
            @Value("${security.jwt.public-key-file:}") String publicKeyFile,
            @Value("${security.jwt.key-id:designgen-rsa-key-1}") String keyId,
            Environment environment) {
        this.keyId = keyId;

        if (privateKeyFile != null && !privateKeyFile.isBlank()) {
            log.info("Loading RSA keys from files: private={}, public={}", privateKeyFile, publicKeyFile);
            this.privateKey = loadPrivateKey(privateKeyFile);
            this.publicKey = publicKeyFile != null && !publicKeyFile.isBlank()
                    ? loadPublicKey(publicKeyFile)
                    : derivePublicKey(this.privateKey);
        } else {
            // A real deployment (yc-prod) generating a fresh ephemeral key on every restart would
            // silently invalidate every issued JWT with no error anywhere - fail fast instead so a
            // misconfigured YC_LOCKBOX_SECRET_IDS is caught at boot, not as mystery session drops.
            if (environment.acceptsProfiles(org.springframework.core.env.Profiles.of("yc-prod"))) {
                throw new IllegalStateException(
                        "security.jwt.private-key-file is not set under the yc-prod profile - "
                                + "refusing to start with an ephemeral JWT key. Check YC_LOCKBOX_SECRET_IDS "
                                + "and Lockbox secret provisioning.");
            }
            log.info("Generating ephemeral RSA key pair for development (no key files configured)");
            java.security.KeyPairGenerator kpg;
            try {
                kpg = java.security.KeyPairGenerator.getInstance("RSA");
                kpg.initialize(2048);
            } catch (Exception e) {
                throw new IllegalStateException("Failed to generate RSA key pair", e);
            }
            java.security.KeyPair pair = kpg.generateKeyPair();
            this.privateKey = (RSAPrivateKey) pair.getPrivate();
            this.publicKey = (RSAPublicKey) pair.getPublic();
        }
    }

    @Override
    public RSAPrivateKey getPrivateKey() {
        return privateKey;
    }

    @Override
    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    @Override
    public String getKeyId() {
        return keyId;
    }

    private RSAPrivateKey loadPrivateKey(String filePath) {
        try {
            String content = readPemFile(filePath);
            byte[] decoded = Base64.getDecoder().decode(content);
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return (RSAPrivateKey) kf.generatePrivate(spec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load RSA private key from: " + filePath, e);
        }
    }

    private RSAPublicKey loadPublicKey(String filePath) {
        try {
            String content = readPemFile(filePath);
            byte[] decoded = Base64.getDecoder().decode(content);
            X509EncodedKeySpec spec = new X509EncodedKeySpec(decoded);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) kf.generatePublic(spec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load RSA public key from: " + filePath, e);
        }
    }

    private RSAPublicKey derivePublicKey(RSAPrivateKey priv) {
        try {
            java.security.spec.RSAPublicKeySpec pubSpec = new java.security.spec.RSAPublicKeySpec(
                    priv.getModulus(), priv.getPrivateExponent());
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) kf.generatePublic(pubSpec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to derive public key from private key", e);
        }
    }

    private String readPemFile(String filePath) throws Exception {
        try (InputStream is = Files.newInputStream(Path.of(filePath))) {
            String content = new String(is.readAllBytes());
            return content
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
        }
    }
}
