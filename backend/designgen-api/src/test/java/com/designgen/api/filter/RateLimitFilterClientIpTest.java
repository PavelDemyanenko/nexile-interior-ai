package com.designgen.api.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

@DisplayName("RateLimitFilter: which client address is limited")
class RateLimitFilterClientIpTest {

    private RateLimitFilter filter(int hops) {
        RateLimiterConfig auth = RateLimiterConfig.custom()
                .limitForPeriod(1).limitRefreshPeriod(Duration.ofMinutes(5)).timeoutDuration(Duration.ZERO).build();
        RateLimitFilter f = new RateLimitFilter(RateLimiterRegistry.of(java.util.Map.of("auth", auth)), new ObjectMapper().findAndRegisterModules());
        ReflectionTestUtils.setField(f, "trustedProxyHops", hops);
        return f;
    }

    private int post(RateLimitFilter f, String xff) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req.setRemoteAddr("10.1.1.1");
        if (xff != null) {
            req.addHeader("X-Forwarded-For", xff);
        }
        MockHttpServletResponse res = new MockHttpServletResponse();
        f.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }

    @Test
    @DisplayName("by default the header is ignored: spoofing it does not buy a fresh limit")
    void headerIgnoredByDefault() throws Exception {
        RateLimitFilter f = filter(0);

        assertThat(post(f, "1.1.1.1")).isEqualTo(200);
        assertThat(post(f, "2.2.2.2")).isEqualTo(429);
    }

    @Test
    @DisplayName("behind one trusted proxy the entry the proxy appended is used, forged leading entries are not")
    void trustsOnlyTheProxyEntry() throws Exception {
        RateLimitFilter f = filter(1);

        assertThat(post(f, "6.6.6.6, 203.0.113.9")).isEqualTo(200);
        // the client forges a different leading entry; the proxy still appends the real address
        assertThat(post(f, "7.7.7.7, 203.0.113.9")).isEqualTo(429);
        // a genuinely different client gets its own budget
        assertThat(post(f, "203.0.113.10")).isEqualTo(200);
    }
}
