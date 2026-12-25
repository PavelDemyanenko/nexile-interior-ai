package com.designgen.domain.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.AppNotification;

public interface NotificationRepository extends JpaRepository<AppNotification, Long> {

    Page<AppNotification> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    Optional<AppNotification> findByNotificationId(String notificationId);

    long countByUserIdAndIsReadFalse(String userId);

    @Modifying
    @Transactional
    @Query("UPDATE AppNotification n SET n.isRead = true WHERE n.notificationId = :notificationId AND n.userId = :userId")
    int markAsRead(@Param("notificationId") String notificationId, @Param("userId") String userId);

    @Modifying
    @Transactional
    @Query("UPDATE AppNotification n SET n.isRead = true WHERE n.userId = :userId AND n.isRead = false")
    int markAllAsRead(@Param("userId") String userId);

    @Modifying
    @Transactional
    @Query("DELETE FROM AppNotification n WHERE n.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}
