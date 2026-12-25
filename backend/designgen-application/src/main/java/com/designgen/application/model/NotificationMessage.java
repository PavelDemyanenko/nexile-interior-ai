package com.designgen.application.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record NotificationMessage(
        String taskId,
        String status,
        Integer progress,
        String message,
        String finalImagePath,
        String error,
        long timestamp) {

    public static NotificationMessage progress(String taskId, String status, int progress, String message) {
        return new NotificationMessage(taskId, status, progress, message, null, null, System.currentTimeMillis());
    }

    public static NotificationMessage completion(String taskId, String finalImagePath) {
        return new NotificationMessage(taskId, "COMPLETED", 100, null, finalImagePath, null, System.currentTimeMillis());
    }

    public static NotificationMessage failure(String taskId, String error) {
        return new NotificationMessage(taskId, "FAILED", 0, null, null, error, System.currentTimeMillis());
    }

    public Map<String, Object> toPayloadMap() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", taskId);
        payload.put("status", status);
        if (progress != null) payload.put("progress", progress);
        if (message != null) payload.put("message", message);
        if (finalImagePath != null) payload.put("finalImagePath", finalImagePath);
        if (error != null) payload.put("error", error);
        payload.put("timestamp", timestamp);
        return payload;
    }
}
