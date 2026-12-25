package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("PrepaidTaskSettlement unit tests")
class PrepaidTaskSettlementTest {

  @Mock private CreditService creditService;
  @Mock private UserRepository userRepository;
  @Mock private FreeGenerationLimiter freeGenerationLimiter;

  @InjectMocks private PrepaidTaskSettlement settlement;

  private DesignTask task(boolean prepaid, Integer creditsSpent) {
    DesignTask t = DesignTask.builder().taskId("t-1").userId("u-1").creditsSpent(creditsSpent).build();
    if (prepaid) {
      t.addMetadata(PrepaidTaskSettlement.PREPAID_KEY, "true");
    }
    return t;
  }

  @Test
  @DisplayName("only tasks marked prepaid are recognised")
  void isPrepaid() {
    assertThat(PrepaidTaskSettlement.isPrepaid(task(true, null))).isTrue();
    assertThat(PrepaidTaskSettlement.isPrepaid(task(false, 5))).isFalse();
    assertThat(PrepaidTaskSettlement.isPrepaid(null)).isFalse();
  }

  @Test
  @DisplayName("a regular (not prepaid) task is never touched")
  void regularTaskIgnored() {
    settlement.settleFailure(task(false, 6));

    verifyNoInteractions(creditService, userRepository, freeGenerationLimiter);
  }

  @Test
  @DisplayName("a failed paid prepaid task gets its credits back")
  void paidIsRefunded() {
    settlement.settleFailure(task(true, 4));

    verify(creditService).refund(org.mockito.ArgumentMatchers.eq("u-1"), org.mockito.ArgumentMatchers.eq(4),
        org.mockito.ArgumentMatchers.eq("t-1"), anyString());
    verify(userRepository, never()).restoreFreeManualGeneration(anyString());
  }

  @Test
  @DisplayName("a failed free prepaid task gets the free right back and no credits move")
  void freeIsRestored() {
    settlement.settleFailure(task(true, null));

    verify(userRepository).restoreFreeManualGeneration("u-1");
    verify(freeGenerationLimiter).release("u-1");
    verify(creditService, never()).refund(anyString(), anyInt(), anyString(), anyString());
  }
}
