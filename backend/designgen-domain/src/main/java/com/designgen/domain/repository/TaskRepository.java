package com.designgen.domain.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.TaskStatus;

public interface TaskRepository extends JpaRepository<DesignTask, Long> {

  Optional<DesignTask> findByTaskId(String taskId);

  /** Admin "all generations" view: newest first, optionally narrowed by status and/or a set of users. */
  Page<DesignTask> findByStatus(TaskStatus status, Pageable pageable);

  Page<DesignTask> findByUserIdIn(Collection<String> userIds, Pageable pageable);

  Page<DesignTask> findByStatusAndUserIdIn(TaskStatus status, Collection<String> userIds, Pageable pageable);

  /** Task counts per status since {@code since} (admin dashboard counters). */
  @Query("SELECT t.status, COUNT(t) FROM DesignTask t WHERE t.startedAt >= :since GROUP BY t.status")
  List<Object[]> countByStatusSince(@Param("since") LocalDateTime since);

  @Query("SELECT t.userId FROM DesignTask t WHERE t.taskId = :taskId")
  Optional<String> findUserIdByTaskId(@Param("taskId") String taskId);

  List<DesignTask> findByUserIdOrderByStartedAtDesc(String userId);

  Page<DesignTask> findByUserId(String userId, Pageable pageable);

  List<DesignTask> findByStatus(TaskStatus status);

  List<DesignTask> findByStatusAndStartedAtBefore(TaskStatus status, LocalDateTime dateTime);

  /** Tasks in {@code status} not touched since {@code dateTime} (a retried old task is "fresh" again, unlike with startedAt). */
  List<DesignTask> findByStatusAndUpdatedAtBefore(TaskStatus status, LocalDateTime dateTime);

  List<DesignTask> findByStatusAndMode(TaskStatus status, GenerationMode mode);

  Page<DesignTask> findByStatusOrderByStartedAtAsc(TaskStatus status, Pageable pageable);

  /**
   * Conditional status transition, guarding against a task being completed/rejected
   * twice (two operators, or a double form submit) - same race class as the
   * idempotency bug already found and fixed once in this codebase (send-list).
   * Returns 0 if {@code taskId} isn't currently in {@code expectedStatus}, meaning
   * the caller lost the race (or the task never was in that status) and must not
   * proceed to overwrite the task's other fields.
   */
  @Modifying
  @Transactional
  @Query("UPDATE DesignTask t SET t.status = :newStatus "
      + "WHERE t.taskId = :taskId AND t.status = :expectedStatus")
  int updateStatusIfCurrent(
      @Param("taskId") String taskId,
      @Param("expectedStatus") TaskStatus expectedStatus,
      @Param("newStatus") TaskStatus newStatus);

  @Query("SELECT t FROM DesignTask t JOIN t.metadata m " +
      "WHERE t.status = :status AND KEY(m) = 'batchJobName' AND VALUE(m) = :batchJobName")
  List<DesignTask> findByStatusAndBatchJobName(
      @Param("status") TaskStatus status, @Param("batchJobName") String batchJobName);

  @Query("SELECT t FROM DesignTask t WHERE t.status = com.designgen.domain.model.TaskStatus.PROCESSING")
  List<DesignTask> findProcessingTasks();

  @Query(
      "SELECT t FROM DesignTask t WHERE t.status IN (com.designgen.domain.model.TaskStatus.PENDING, com.designgen.domain.model.TaskStatus.PROCESSING)")
  List<DesignTask> findPendingTasks();

  List<DesignTask> findByPresetSlug(String presetSlug);

  @Modifying
  @Transactional
  @Query("UPDATE DesignTask t SET t.status = :status WHERE t.taskId = :taskId")
  void updateStatus(@Param("taskId") String taskId, @Param("status") TaskStatus status);

  @Modifying
  @Transactional
  @Query("UPDATE DesignTask t SET t.currentStep = :step WHERE t.taskId = :taskId")
  void updateProgress(@Param("taskId") String taskId, @Param("step") Integer step);

  long countByStatus(TaskStatus status);

  long countByUserId(String userId);

  @Query(
      "SELECT t FROM DesignTask t WHERE t.status = com.designgen.domain.model.TaskStatus.COMPLETED "
          + "AND t.completedAt BETWEEN :start AND :end")
  List<DesignTask> findCompletedBetween(
      @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

  @Query(
      "SELECT t FROM DesignTask t WHERE t.status = com.designgen.domain.model.TaskStatus.FAILED "
          + "AND t.startedAt > :since")
  List<DesignTask> findFailedSince(@Param("since") LocalDateTime since);
}
