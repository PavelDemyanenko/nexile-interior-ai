package com.designgen.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Abuse brakes on the free manual generation (a hand-made result the operator produces, so every
 * claim costs real time). The per-account "once" guarantee lives in the database; this adds two
 * cheap limits that do not need e-mail confirmation:
 * <ul>
 *   <li>a <b>daily cap</b> over all users ({@code manual.free-generation.daily-cap}, 0 = unlimited) -
 *       a hard ceiling on operator workload however many accounts are created;</li>
 *   <li>one free generation per <b>device</b> (the app's stable install id, {@code X-Device-Id}) - trivial
 *       to forge, so it only raises the price of scripted farming, it is not a security boundary. An
 *       IP-based limit is deliberately not used: mobile carriers put thousands of real users behind one
 *       address.</li>
 * </ul>
 * Redis being unavailable fails open (a broken cache must not block a legitimate first generation).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FreeGenerationLimiter {

    private static final String DAY_KEY = "free-gen:day:";
    private static final String DEVICE_KEY = "free-gen:device:";
    private static final String USER_DEVICE_KEY = "free-gen:user-device:";
    private static final Duration DEVICE_TTL = Duration.ofDays(400);

    private final StringRedisTemplate redis;

    @Value("${manual.free-generation.daily-cap:20}")
    private int dailyCap = 20;

    @Value("${manual.free-generation.per-device:true}")
    private boolean perDevice = true;

    /** Reserves a slot for {@code userId}; throws {@code FREE_GENERATION_LIMIT_REACHED} when a limit is hit. */
    public void acquire(String userId, String deviceId) {
        String dayKey = DAY_KEY + LocalDate.now(ZoneOffset.UTC);
        boolean counted = false;
        try {
            if (dailyCap > 0) {
                Long used = redis.opsForValue().increment(dayKey);
                redis.expire(dayKey, Duration.ofDays(2));
                counted = true;
                if (used != null && used > dailyCap) {
                    redis.opsForValue().decrement(dayKey);
                    log.warn("Free manual generation daily cap ({}) reached", dailyCap);
                    throw new BusinessException(
                            "Free generations for today are used up, please try again tomorrow",
                            ErrorCodes.FREE_GENERATION_LIMIT_REACHED);
                }
            }
            if (perDevice && deviceId != null && !deviceId.isBlank()) {
                String deviceKey = DEVICE_KEY + hash(deviceId);
                Boolean firstClaim = redis.opsForValue().setIfAbsent(deviceKey, userId, DEVICE_TTL);
                if (Boolean.FALSE.equals(firstClaim) && !userId.equals(redis.opsForValue().get(deviceKey))) {
                    if (counted) {
                        redis.opsForValue().decrement(dayKey);
                    }
                    log.warn("Free manual generation already claimed from this device (user {})", userId);
                    throw new BusinessException(
                            "The free generation was already used on this device",
                            ErrorCodes.FREE_GENERATION_LIMIT_REACHED);
                }
                redis.opsForValue().set(USER_DEVICE_KEY + userId, deviceKey, DEVICE_TTL);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Free generation limiter unavailable, allowing the claim: {}", e.getMessage());
        }
    }

    /** Gives the device its free generation back (the operator rejected the task through no fault of the user). */
    public void release(String userId) {
        try {
            String deviceKey = redis.opsForValue().get(USER_DEVICE_KEY + userId);
            if (deviceKey != null) {
                redis.delete(deviceKey);
                redis.delete(USER_DEVICE_KEY + userId);
            }
        } catch (RuntimeException e) {
            log.warn("Free generation limiter release failed for user {}: {}", userId, e.getMessage());
        }
    }

    private static String hash(String deviceId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(deviceId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
