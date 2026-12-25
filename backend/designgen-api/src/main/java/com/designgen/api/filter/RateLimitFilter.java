package com.designgen.api.filter;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.designgen.api.config.ApiRateLimiterConfig;
import com.designgen.api.dto.response.ErrorResponse;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiterRegistry apiRateLimiterRegistry;
    private final ObjectMapper objectMapper;

    /**
     * How many reverse proxies (API gateway, load balancer) sit in front of this app and append to
     * {@code X-Forwarded-For}. 0 (default) ignores the header entirely - it is client-controlled, so
     * trusting it lets anyone dodge the per-IP limit by inventing an address per request. With N
     * trusted hops the client IP is the entry N-th from the right, the one our own proxy added.
     */
    @Value("${api.rate-limiter.trusted-proxy-hops:0}")
    private int trustedProxyHops;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        String group = resolveGroup(path);

        if (group == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = resolveKey(request, group);
        String limiterName = group + ":" + key;

        RateLimiter rateLimiter = apiRateLimiterRegistry.rateLimiter(limiterName, group);

        try {
            RateLimiter.waitForPermission(rateLimiter);
        } catch (RequestNotPermitted e) {
            log.warn("Rate limit exceeded: group={}, key={}, path={}", group, key, path);
            writeTooManyRequests(response, path);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveGroup(String path) {
        if (path.equals("/api/v1/auth/register")) {
            return ApiRateLimiterConfig.GROUP_REGISTER;
        }
        if (path.equals("/api/v1/auth/guest")) {
            return ApiRateLimiterConfig.GROUP_GUEST;
        }
        if (path.startsWith("/api/v1/internal/")) {
            return ApiRateLimiterConfig.GROUP_INTERNAL;
        }
        if (path.startsWith("/api/v1/auth/")) {
            return ApiRateLimiterConfig.GROUP_AUTH;
        }
        if (path.startsWith("/api/v1/design/generate")) {
            return ApiRateLimiterConfig.GROUP_DESIGN;
        }
        if (path.startsWith("/api/v1/uploads")) {
            return ApiRateLimiterConfig.GROUP_UPLOAD;
        }
        if (path.startsWith("/api/v1/orders")) {
            return ApiRateLimiterConfig.GROUP_ORDERS;
        }
        if (path.startsWith("/api/v1/products/send-list")) {
            return ApiRateLimiterConfig.GROUP_PRODUCTS;
        }
        // Static images are fetched in bursts (galleries, catalogs) and cost almost nothing: not limited.
        if (path.startsWith("/api/") && !path.startsWith("/api/v1/files/")) {
            return ApiRateLimiterConfig.GROUP_DEFAULT;
        }
        return null;
    }

    private String resolveKey(HttpServletRequest request, String group) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            String subject = jwt.getSubject();
            if (subject != null && !subject.isBlank()) {
                return subject;
            }
        }
        return getClientIp(request);
    }

    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (trustedProxyHops > 0 && xff != null && !xff.isBlank()) {
            String[] hops = xff.split(",");
            int index = hops.length - trustedProxyHops;
            if (index >= 0) {
                return hops[index].trim();
            }
        }
        return request.getRemoteAddr();
    }

    private void writeTooManyRequests(HttpServletResponse response, String path) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ErrorResponse body = ErrorResponse.of(
                "Rate limit exceeded. Please try again later.",
                ErrorCodes.RATE_LIMITED,
                HttpStatus.TOO_MANY_REQUESTS.value(),
                path);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
