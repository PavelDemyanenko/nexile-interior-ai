package com.designgen.api.security;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

public interface JwtKeyProvider {

    RSAPrivateKey getPrivateKey();

    RSAPublicKey getPublicKey();

    String getKeyId();
}
