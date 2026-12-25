package com.designgen.application.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.billing.service.CreditService;
import com.designgen.billing.service.SubscriptionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditManager {

  private final SubscriptionService subscriptionService;
  private final CreditService creditService;

  public boolean hasEnoughCredits(String userId, int cost) {
    return creditService.hasEnoughCredits(userId, cost);
  }

  @Transactional
  public void recordUsage(String userId, int creditsSpent, boolean wasFast) {
    subscriptionService.recordUsage(userId, creditsSpent, wasFast);
  }

  @Transactional
  public void refundGeneration(String userId, int creditsSpent, boolean wasFast) {
    if (creditsSpent <= 0 || userId == null) {
      return;
    }
    creditService.refund(userId, creditsSpent, null, "Refund for failed generation");
    subscriptionService.revertUsage(userId, creditsSpent, wasFast);
  }
}
