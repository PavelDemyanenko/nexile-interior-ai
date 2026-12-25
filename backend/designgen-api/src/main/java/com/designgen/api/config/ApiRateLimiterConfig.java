package com.designgen.api.config;

import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

@Configuration
public class ApiRateLimiterConfig {

    public static final String GROUP_AUTH = "auth";
    public static final String GROUP_DESIGN = "design";
    public static final String GROUP_UPLOAD = "upload";
    public static final String GROUP_ORDERS = "orders";
    public static final String GROUP_PRODUCTS = "products";
    /** Account creation: far stricter than login (each new account gets a free manual generation). */
    public static final String GROUP_REGISTER = "register";
    public static final String GROUP_GUEST = "guest";
    /** Server-to-server webhooks (secret in the path): brakes guessing the secret. */
    public static final String GROUP_INTERNAL = "internal";
    /** Everything else under /api/: a generous ceiling so no endpoint is completely unlimited. */
    public static final String GROUP_DEFAULT = "default";

    @Bean
    public RateLimiterRegistry apiRateLimiterRegistry(
            @Value("${api.rate-limiter.auth.limit:10}") int authLimit,
            @Value("${api.rate-limiter.auth.period:1m}") Duration authPeriod,
            @Value("${api.rate-limiter.auth.timeout:0s}") Duration authTimeout,
            @Value("${api.rate-limiter.design.limit:10}") int designLimit,
            @Value("${api.rate-limiter.design.period:1m}") Duration designPeriod,
            @Value("${api.rate-limiter.design.timeout:0s}") Duration designTimeout,
            @Value("${api.rate-limiter.upload.limit:20}") int uploadLimit,
            @Value("${api.rate-limiter.upload.period:1m}") Duration uploadPeriod,
            @Value("${api.rate-limiter.upload.timeout:0s}") Duration uploadTimeout,
            @Value("${api.rate-limiter.orders.limit:30}") int ordersLimit,
            @Value("${api.rate-limiter.orders.period:1m}") Duration ordersPeriod,
            @Value("${api.rate-limiter.orders.timeout:0s}") Duration ordersTimeout,
            @Value("${api.rate-limiter.products.limit:5}") int productsLimit,
            @Value("${api.rate-limiter.products.period:1m}") Duration productsPeriod,
            @Value("${api.rate-limiter.products.timeout:0s}") Duration productsTimeout,
            @Value("${api.rate-limiter.register.limit:10}") int registerLimit,
            @Value("${api.rate-limiter.register.period:1h}") Duration registerPeriod,
            @Value("${api.rate-limiter.guest.limit:10}") int guestLimit,
            @Value("${api.rate-limiter.guest.period:1h}") Duration guestPeriod,
            @Value("${api.rate-limiter.internal.limit:60}") int internalLimit,
            @Value("${api.rate-limiter.internal.period:1m}") Duration internalPeriod,
            @Value("${api.rate-limiter.default.limit:300}") int defaultLimit,
            @Value("${api.rate-limiter.default.period:1m}") Duration defaultPeriod,
            @Value("${api.rate-limiter.enabled:true}") boolean enabled) {

        RateLimiterConfig authConfig = buildConfig(authLimit, authPeriod, authTimeout, enabled);
        RateLimiterConfig designConfig = buildConfig(designLimit, designPeriod, designTimeout, enabled);
        RateLimiterConfig uploadConfig = buildConfig(uploadLimit, uploadPeriod, uploadTimeout, enabled);
        RateLimiterConfig ordersConfig = buildConfig(ordersLimit, ordersPeriod, ordersTimeout, enabled);
        RateLimiterConfig productsConfig = buildConfig(productsLimit, productsPeriod, productsTimeout, enabled);

        RateLimiterConfig registerConfig = buildConfig(registerLimit, registerPeriod, Duration.ZERO, enabled);
        RateLimiterConfig guestConfig = buildConfig(guestLimit, guestPeriod, Duration.ZERO, enabled);
        RateLimiterConfig internalConfig = buildConfig(internalLimit, internalPeriod, Duration.ZERO, enabled);
        RateLimiterConfig defaultConfig = buildConfig(defaultLimit, defaultPeriod, Duration.ZERO, enabled);

        return RateLimiterRegistry.of(Map.of(
                GROUP_REGISTER, registerConfig,
                GROUP_GUEST, guestConfig,
                GROUP_INTERNAL, internalConfig,
                GROUP_DEFAULT, defaultConfig,
                GROUP_AUTH, authConfig,
                GROUP_DESIGN, designConfig,
                GROUP_UPLOAD, uploadConfig,
                GROUP_ORDERS, ordersConfig,
                GROUP_PRODUCTS, productsConfig));
    }

    private RateLimiterConfig buildConfig(int limit, Duration period, Duration timeout, boolean enabled) {
        return RateLimiterConfig.custom()
                .limitForPeriod(enabled ? limit : Integer.MAX_VALUE)
                .limitRefreshPeriod(period)
                .timeoutDuration(timeout)
                .build();
    }
}
