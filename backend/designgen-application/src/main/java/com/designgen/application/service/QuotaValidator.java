package com.designgen.application.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.billing.service.SubscriptionService;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuotaValidator {

  private final SubscriptionService subscriptionService;
  private final CurrentUserProvider currentUserProvider;

  @Transactional
  public void validateResolution(String userId, Resolution resolution) {
    if (resolution != null
        && !subscriptionService.canGenerateAtResolution(userId, resolution)) {
      throw new BusinessException(
          "Your plan does not support " + resolution.getCode() + " resolution",
          ErrorCodes.RESOLUTION_NOT_ALLOWED);
    }

    if (Resolution.RES_4K == resolution
        && !currentUserProvider.hasRole("PREMIUM")) {
      throw new BusinessException(
          "PREMIUM role required for 4K generation",
          ErrorCodes.RESOLUTION_NOT_ALLOWED);
    }
  }

  /**
   * The requested mode is used as-is: the wallet balance is the only limit (checked by the
   * caller), so there is no automatic FAST -> RELAX downgrade.
   */
  public QuotaResult resolveEffectiveMode(String userId, GenerationMode requestedMode) {
    return new QuotaResult(requestedMode, false);
  }

  public record QuotaResult(GenerationMode effectiveMode, boolean autoSwitched) {
  }
}
