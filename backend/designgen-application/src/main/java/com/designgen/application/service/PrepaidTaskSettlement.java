package com.designgen.application.service;

import org.springframework.stereotype.Service;

import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * TEMPORARY (see {@link ManualAutoFulfilment}): a "prepaid" task is a manual generation that is fulfilled by the AI
 * pipeline. The pipeline neither checks the balance nor charges such a task; what the user was shown is settled at
 * submission ({@code creditsSpent} = the manual price, {@code 0}/null = the one free claim). This class settles a failure:
 * a paid task gets its credits back, a free one gets its right restored.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrepaidTaskSettlement {

  /** {@link DesignTask} metadata key marking a prepaid task. */
  public static final String PREPAID_KEY = "prepaid";

  private final CreditService creditService;
  private final UserRepository userRepository;
  private final FreeGenerationLimiter freeGenerationLimiter;

  public static boolean isPrepaid(DesignTask task) {
    return task != null && "true".equals(task.getMetadata(PREPAID_KEY));
  }

  public void settleFailure(DesignTask task) {
    if (!isPrepaid(task) || task.getUserId() == null) {
      return;
    }
    Integer paid = task.getCreditsSpent();
    if (paid != null && paid > 0) {
      creditService.refund(task.getUserId(), paid, task.getTaskId(), "Manual generation failed: " + task.getTaskId());
      log.info("Refunded {} credits for failed prepaid task {}", paid, task.getTaskId());
    } else {
      userRepository.restoreFreeManualGeneration(task.getUserId());
      freeGenerationLimiter.release(task.getUserId());
      log.info("Restored the free manual generation for failed prepaid task {}", task.getTaskId());
    }
  }
}
