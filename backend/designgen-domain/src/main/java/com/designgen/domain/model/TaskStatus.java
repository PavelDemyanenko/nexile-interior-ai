package com.designgen.domain.model;

public enum TaskStatus {
  PENDING,
  PROCESSING,
  RELAX,
  /**
   * Free (0 CR) generation being fulfilled by a human operator instead of the AI
   * pipeline - deliberately not RELAX, which carries Google-Batch-specific
   * background reconciliation ({@code BatchFallbackScheduler},
   * {@code BatchAggregator.recoverPendingOnStartup}) that must not touch these
   * tasks, and which {@code boostTask} treats as boostable.
   */
  AWAITING_OPERATOR,
  COMPLETED,
  FAILED
}
