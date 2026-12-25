package com.designgen.domain.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.DesignGeneration;

@Repository
public interface DesignGenerationRepository extends JpaRepository<DesignGeneration, Long> {
    Optional<DesignGeneration> findByGenerationId(String generationId);

    Page<DesignGeneration> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    Page<DesignGeneration> findByUserIdAndStyleOrderByCreatedAtDesc(String userId, String style, Pageable pageable);

    Page<DesignGeneration> findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(
            String userId, LocalDateTime after, Pageable pageable);

    Page<DesignGeneration> findByUserIdAndStyleAndCreatedAtAfterOrderByCreatedAtDesc(
            String userId, String style, LocalDateTime after, Pageable pageable);

    List<DesignGeneration> findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(
            String userId, LocalDateTime after);

    long countByUserIdAndCreatedAtAfter(String userId, LocalDateTime after);

    /** All of a user's generations, for AccountDeletionLifecycle to delete the stored images for. */
    List<DesignGeneration> findByUserId(String userId);
}