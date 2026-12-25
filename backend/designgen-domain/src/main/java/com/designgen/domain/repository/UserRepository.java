package com.designgen.domain.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUserId(String userId);

    List<User> findByUserIdIn(Collection<String> userIds);

    /** Admin search: ids of the users whose email contains {@code q} (case-insensitive). */
    @Query("SELECT u.userId FROM User u WHERE LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))")
    List<String> findUserIdsByEmailContaining(@Param("q") String q);

    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByUserId(String userId);

    /** Accounts whose deletion was requested long enough ago for AccountDeletionLifecycle to anonymize. */
    List<User> findByDeletionRequestedAtBeforeAndAnonymizedAtIsNull(LocalDateTime cutoff);

    /**
     * Atomic claim of the one-time free manual generation right - a conditional
     * UPDATE rather than a Redis lock, mirroring the same race class already found
     * and fixed once in this codebase (send-list idempotency). Returns the number
     * of rows updated: 0 means the right was already claimed (or a concurrent
     * request won the race).
     */
    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.freeManualGenerationClaimedAt = CURRENT_TIMESTAMP "
        + "WHERE u.userId = :userId AND u.freeManualGenerationClaimedAt IS NULL")
    int claimFreeManualGeneration(@Param("userId") String userId);

    /** Restores the right after an operator rejects a task the user wasn't at fault for. */
    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.freeManualGenerationClaimedAt = NULL WHERE u.userId = :userId")
    void restoreFreeManualGeneration(@Param("userId") String userId);

    /**
     * REQUIRES_NEW, not REQUIRED: called from AuthService.register()'s post-commit
     * hook (TransactionSynchronization.afterCommit(), via syncWithIdentityHub),
     * where a REQUIRED write silently reuses the enclosing (already-committed)
     * transaction's stale synchronization state instead of opening a fresh one and
     * never durably commits - the same bug confirmed live for the free-manual-
     * generation offer notification created from the same hook (see
     * NotificationService.createNotification). Going through the repository proxy
     * here (rather than a same-class @Transactional method) also sidesteps the
     * Spring self-invocation trap that would silently ignore the annotation.
     */
    @Modifying
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Query("UPDATE User u SET u.identityHubUserId = :identityHubUserId WHERE u.userId = :userId")
    void updateIdentityHubUserId(@Param("userId") String userId, @Param("identityHubUserId") String identityHubUserId);
}
