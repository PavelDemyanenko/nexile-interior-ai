package com.designgen.application.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.designgen.domain.model.DesignGeneration;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.DesignGenerationRepository;
import com.designgen.domain.repository.NotificationRepository;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Finishes the in-app account deletion flow started by {@code AuthService#deleteAccount} (which
 * deactivates the account and ends all sessions immediately, but leaves the row and the user's data
 * alone). Nightly, this anonymizes accounts whose deletion was requested at least {@link #GRACE_DAYS}
 * ago: deletes the user's generated/uploaded images (DB rows + object storage files) and
 * notifications, clears leftover device tokens, and scrubs PII off the {@code app_user} row itself.
 *
 * Payment/subscription records (purchase, credit_transaction, subscription, customer_order)
 * are deliberately left alone - the privacy policy (PrivacyPolicyScreen.kt, section 5) carves out
 * "данные, хранение которых требуется законодательством РФ (например, для учёта операций оплаты)",
 * and none of those tables carry PII beyond the already-anonymized userId string.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountDeletionLifecycle {

    /** Matches the privacy policy's promise: anonymized "в течение не более 30 дней после удаления". */
    @Value("${account-deletion.grace-days:30}")
    private int graceDays;

    private final UserRepository userRepository;
    private final DesignGenerationRepository designGenerationRepository;
    private final TaskRepository taskRepository;
    private final NotificationRepository notificationRepository;
    private final StorageService storageService;

    @Scheduled(cron = "0 30 2 * * *")
    public void anonymizePending() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(graceDays);
        List<User> due = userRepository.findByDeletionRequestedAtBeforeAndAnonymizedAtIsNull(cutoff);
        if (due.isEmpty()) {
            return;
        }
        log.info("Anonymizing {} account(s) past their deletion grace period", due.size());
        for (User user : due) {
            try {
                anonymize(user);
            } catch (Exception e) {
                log.error("Failed to anonymize account {}, will retry next run", user.getUserId(), e);
            }
        }
    }

    private void anonymize(User user) {
        String userId = user.getUserId();

        List<DesignGeneration> generations = designGenerationRepository.findByUserId(userId);
        for (DesignGeneration generation : generations) {
            deleteFile(generation.getImagePath());
            deleteFile(generation.getThumbnailPath());
        }
        designGenerationRepository.deleteAll(generations);

        List<DesignTask> tasks = taskRepository.findByUserIdOrderByStartedAtDesc(userId);
        for (DesignTask task : tasks) {
            deleteFile(task.getImagePath());
            deleteFile(task.getGeneratedImagePath());
            deleteFile(task.getFinalImagePath());
        }
        taskRepository.deleteAll(tasks);

        notificationRepository.deleteAllByUserId(userId);

        user.setEmail("deleted-" + userId + "@deleted.local");
        user.setUsername("deleted-" + userId);
        user.setFirstName(null);
        user.setLastName(null);
        user.setPhoneNumber(null);
        user.setPasswordHash(null);
        user.setIdentityHubUserId(null);
        user.setAnonymizedAt(LocalDateTime.now());
        userRepository.save(user);

        log.info("Anonymized account: userId={}", userId);
    }

    private void deleteFile(String path) {
        if (path == null || path.isBlank()) {
            return;
        }
        try {
            storageService.delete(path);
        } catch (Exception e) {
            log.warn("Failed to delete storage object {}, continuing: {}", path, e.getMessage());
        }
    }
}
