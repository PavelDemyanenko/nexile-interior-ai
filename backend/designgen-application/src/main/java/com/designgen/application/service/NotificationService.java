package com.designgen.application.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.AppNotification;
import com.designgen.domain.repository.NotificationRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;

    /**
     * REQUIRES_NEW, not the default REQUIRED: this is called from
     * AuthService.register()'s post-commit hook (TransactionSynchronization
     * .afterCommit()), where Spring's synchronization bookkeeping is still
     * "active" even though the enclosing transaction's connection has already
     * committed - a REQUIRED call there silently reuses that stale, already-
     * committed resource instead of opening a fresh one, so the insert is
     * built but never durably committed (confirmed live: the success log line
     * fires, but no row lands in the DB). REQUIRES_NEW forces a genuinely
     * independent transaction regardless of caller context, which is also
     * simply correct for a fire-and-forget side effect like this everywhere
     * else it's called from (NotificationManager already treats failures here
     * as non-fatal, wrapping calls in try/catch).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createNotification(String userId, String taskId, String type,
                                    String title, String message, String imagePath) {
        AppNotification notification = AppNotification.builder()
                .notificationId(UUID.randomUUID().toString())
                .userId(userId)
                .taskId(taskId)
                .type(type)
                .title(title)
                .message(message)
                .imagePath(imagePath)
                .isRead(false)
                .build();
        notificationRepository.save(notification);
        log.info("Notification created: userId={}, type={}, taskId={}", userId, type, taskId);
    }

    @Transactional(readOnly = true)
    public Page<AppNotification> getNotifications(String userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(String userId) {
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAsRead(String notificationId, String userId) {
        int updated = notificationRepository.markAsRead(notificationId, userId);
        if (updated == 0) {
            throw new BusinessException("Notification not found or access denied",
                    ErrorCodes.AUTHORIZATION_FAILED);
        }
    }

    @Transactional
    public void markAllAsRead(String userId) {
        int updated = notificationRepository.markAllAsRead(userId);
        log.info("Marked {} notifications as read for user {}", updated, userId);
    }
}
