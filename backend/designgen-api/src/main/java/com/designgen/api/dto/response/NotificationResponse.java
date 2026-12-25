package com.designgen.api.dto.response;

import java.time.LocalDateTime;

import com.designgen.domain.model.AppNotification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {

    private String notificationId;
    private String taskId;
    private String type;
    private String title;
    private String message;
    private String imagePath;
    private Boolean isRead;
    private LocalDateTime createdAt;

    public static NotificationResponse from(AppNotification n) {
        if (n == null) return null;
        return NotificationResponse.builder()
                .notificationId(n.getNotificationId())
                .taskId(n.getTaskId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .imagePath(n.getImagePath())
                .isRead(n.getIsRead())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
