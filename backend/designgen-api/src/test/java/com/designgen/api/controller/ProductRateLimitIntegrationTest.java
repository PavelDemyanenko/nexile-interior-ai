package com.designgen.api.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Confirms the GROUP_PRODUCTS rate limiter (ApiRateLimiterConfig, wired to
 * /api/v1/products/send-list in RateLimitFilter) actually engages for this
 * endpoint specifically, rather than just existing as an unused config block.
 */
@DisplayName("Product send-list rate limiter Integration Tests")
@TestPropertySource(properties = {
        "api.rate-limiter.enabled=true",
        "api.rate-limiter.products.limit=2",
})
class ProductRateLimitIntegrationTest extends BaseIntegrationTest {

    @Test
    @DisplayName("PROD-RL-01: exceeding the products rate limit returns 429")
    void shouldRateLimitSendListRequests() {
        String body = "{\"taskId\": \"no-such-task\", \"email\": \"buyer@example.com\"}";

        for (int i = 0; i < 2; i++) {
            var result = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .exchange();
            // The task doesn't exist, so these are 404s — what matters is that they're
            // not yet rate-limited (i.e. the limiter let them through).
            assertThat(result).hasStatus(404);
        }

        var throttled = mockMvcTester.post()
                .uri("/api/v1/products/send-list")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();

        assertThat(throttled).hasStatus(429);
    }
}
