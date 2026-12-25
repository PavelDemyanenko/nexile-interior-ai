package com.designgen.api.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefaultJwtKeyProviderTest {

    @Test
    void generatesEphemeralKeyWhenNoFileConfiguredAndNotYcProd() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");

        DefaultJwtKeyProvider provider = new DefaultJwtKeyProvider("", "", "key-1", env);

        assertThat(provider.getPrivateKey()).isNotNull();
        assertThat(provider.getPublicKey()).isNotNull();
    }

    @Test
    void refusesToStartWithEphemeralKeyUnderYcProdProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("yc-prod");

        assertThatThrownBy(() -> new DefaultJwtKeyProvider("", "", "key-1", env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("yc-prod");
    }
}
