package com.designgen.application.service;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.designgen.application.model.NotificationMessage;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class RedisProgressNotifier implements ProgressNotifier {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String CHANNEL = "designgen:notifications";
    private static final String STATUS_KEY_PREFIX = "task:status:";
    private static final String PRODUCTS_KEY_PREFIX = "task:products:";
    private static final Duration STATUS_TTL = Duration.ofHours(1);
    private static final Duration PRODUCTS_TTL = Duration.ofDays(7);
    private static final TypeReference<List<Object>> PRODUCTS_TYPE = new TypeReference<>() {};

    @Override
    public void notifyProgress(String taskId, String status, int progress, String message) {
        publish(NotificationMessage.progress(taskId, status, progress, message));
    }

    @Override
    public void notifyCompletion(String taskId, String finalImagePath) {
        publish(NotificationMessage.completion(taskId, finalImagePath));
    }

    @Override
    public void notifyFailure(String taskId, String error) {
        publish(NotificationMessage.failure(taskId, error));
    }

    private void publish(NotificationMessage notification) {
        try {
            String json = objectMapper.writeValueAsString(notification);
            redisTemplate.convertAndSend(CHANNEL, json);
            cacheStatus(notification, json);
        } catch (Exception e) {
            log.error("Failed to publish notification to Redis: taskId={}", notification.taskId(), e);
        }
    }

    private void cacheStatus(NotificationMessage notification, String json) {
        try {
            String key = STATUS_KEY_PREFIX + notification.taskId();
            redisTemplate.opsForValue().set(key, json, STATUS_TTL);
        } catch (Exception e) {
            log.warn("Failed to cache task status in Redis: taskId={}", notification.taskId(), e);
        }
    }

    public String getCachedStatus(String taskId) {
        try {
            return redisTemplate.opsForValue().get(STATUS_KEY_PREFIX + taskId);
        } catch (Exception e) {
            log.warn("Failed to read cached task status from Redis: taskId={}", taskId, e);
            return null;
        }
    }

    public void saveProducts(String taskId, List<Object> products) {
        try {
            String json = objectMapper.writeValueAsString(products);
            redisTemplate.opsForValue().set(PRODUCTS_KEY_PREFIX + taskId, json, PRODUCTS_TTL);
        } catch (Exception e) {
            log.warn("Failed to cache products in Redis: taskId={}", taskId, e);
        }
    }

    public List<Object> getProducts(String taskId) {
        try {
            String json = redisTemplate.opsForValue().get(PRODUCTS_KEY_PREFIX + taskId);
            if (json == null || json.isBlank()) {
                return List.of();
            }
            return objectMapper.readValue(json, PRODUCTS_TYPE);
        } catch (Exception e) {
            log.warn("Failed to read cached products from Redis: taskId={}", taskId, e);
            return List.of();
        }
    }
}
