package com.designgen.application.service;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String KEY_PREFIX = "idempotency:";
    private static final Duration KEY_TTL = Duration.ofMinutes(30);

    // Sentinel written by tryAcquire while a request is in flight. Never returned by
    // getExistingResponse - callers that store a real response always JSON-serialize it,
    // and json for any object or string is never exactly this bare token, so a caller
    // racing in while another holds the lock must not see this marker as a real cached
    // response (it isn't a response, and the in-flight caller may still fail).
    private static final String PENDING_MARKER = "PENDING";

    public String getExistingResponse(String userId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return null;
        }
        try {
            String key = buildKey(userId, idempotencyKey);
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null && !PENDING_MARKER.equals(cached)) {
                log.info("Idempotency hit: userId={}, key={}", userId, idempotencyKey);
                return cached;
            }
        } catch (Exception e) {
            log.warn("Failed to check idempotency key: userId={}, key={}", userId, idempotencyKey, e);
        }
        return null;
    }

    public boolean tryAcquire(String userId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return true;
        }
        try {
            String key = buildKey(userId, idempotencyKey);
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(key, PENDING_MARKER, KEY_TTL);
            return Boolean.TRUE.equals(acquired);
        } catch (Exception e) {
            log.warn("Failed to acquire idempotency key: userId={}, key={}", userId, idempotencyKey, e);
            return true;
        }
    }

    /**
     * Releases a lock acquired via {@link #tryAcquire}, for callers whose request
     * turned out to be a no-op (validation/state failure) rather than something worth
     * caching — without this, the PENDING marker would block a legitimate retry with
     * the same key for the rest of the TTL.
     */
    public void release(String userId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        try {
            redisTemplate.delete(buildKey(userId, idempotencyKey));
        } catch (Exception e) {
            log.warn("Failed to release idempotency key: userId={}, key={}", userId, idempotencyKey, e);
        }
    }

    public void storeResponse(String userId, String idempotencyKey, Object response) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        try {
            String key = buildKey(userId, idempotencyKey);
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(key, json, KEY_TTL);
        } catch (Exception e) {
            log.warn("Failed to store idempotency response: userId={}, key={}", userId, idempotencyKey, e);
        }
    }

    private String buildKey(String userId, String idempotencyKey) {
        return KEY_PREFIX + userId + ":" + idempotencyKey;
    }
}
