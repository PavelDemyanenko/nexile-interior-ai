package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.application.graph.DesignState;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

@ExtendWith(MockitoExtension.class)
@DisplayName("ManualAutoFulfilment unit tests (temporary: manual generations run through the AI pipeline)")
class ManualAutoFulfilmentTest {

  @Mock private UserRepository userRepository;
  @Mock private PresetRepository presetRepository;
  @Mock private ImageGenerationTool imageGenerationTool;
  @Mock private CreditService creditService;
  @Mock private QuotaValidator quotaValidator;
  @Mock private FreeGenerationLimiter freeGenerationLimiter;
  @Mock private DesignGeneratorService designGeneratorService;

  @InjectMocks private ManualAutoFulfilment fulfilment;

  private static final String USER = "user-1";
  private static final String IMAGE = "uploads/room.jpg";
  private static final String PRESET = "scandi-hygge";

  private DesignState started() {
    return DesignState.initial("task-1", USER, IMAGE);
  }

  @Nested
  @DisplayName("startFree")
  class StartFree {

    @Test
    @DisplayName("a guest without an account gets ACCOUNT_REQUIRED and nothing is claimed")
    void guestIsRejected() {
      when(userRepository.existsByUserId(USER)).thenReturn(false);

      assertThatThrownBy(() -> fulfilment.startFree(USER, IMAGE, PRESET, null, "dev"))
          .isInstanceOf(BusinessException.class)
          .hasFieldOrPropertyWithValue("code", ErrorCodes.ACCOUNT_REQUIRED);
      verify(userRepository, never()).claimFreeManualGeneration(anyString());
    }

    @Test
    @DisplayName("an already used free generation is rejected and no task is started")
    void alreadyUsed() {
      when(userRepository.existsByUserId(USER)).thenReturn(true);
      when(userRepository.claimFreeManualGeneration(USER)).thenReturn(0);

      assertThatThrownBy(() -> fulfilment.startFree(USER, IMAGE, PRESET, null, "dev"))
          .isInstanceOf(BusinessException.class)
          .hasFieldOrPropertyWithValue("code", ErrorCodes.MANUAL_GENERATION_ALREADY_USED);
      verify(designGeneratorService, never()).submitPrepaid(any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("success: a prepaid 1K task is submitted for 0 CR and no credits move at all")
    void success() {
      when(userRepository.existsByUserId(USER)).thenReturn(true);
      when(userRepository.claimFreeManualGeneration(USER)).thenReturn(1);
      when(designGeneratorService.submitPrepaid(USER, IMAGE, "prompt", PRESET, Resolution.RES_1K, 0))
          .thenReturn(started());

      String taskId = fulfilment.startFree(USER, IMAGE, PRESET, "prompt", "dev");

      assertThat(taskId).isEqualTo("task-1");
      verify(freeGenerationLimiter).acquire(USER, "dev");
      verifyNoInteractions(creditService);
    }

    @Test
    @DisplayName("a limiter rejection restores the claimed right and starts nothing")
    void limiterRejection() {
      when(userRepository.existsByUserId(USER)).thenReturn(true);
      when(userRepository.claimFreeManualGeneration(USER)).thenReturn(1);
      doThrow(new BusinessException("cap", ErrorCodes.FREE_GENERATION_LIMIT_REACHED))
          .when(freeGenerationLimiter).acquire(USER, "dev");

      assertThatThrownBy(() -> fulfilment.startFree(USER, IMAGE, PRESET, null, "dev"))
          .isInstanceOf(BusinessException.class);

      verify(userRepository).restoreFreeManualGeneration(USER);
      verify(designGeneratorService, never()).submitPrepaid(any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("if the task cannot be started the free right is restored and the limiter slot released")
    void startFailureIsReverted() {
      when(userRepository.existsByUserId(USER)).thenReturn(true);
      when(userRepository.claimFreeManualGeneration(USER)).thenReturn(1);
      when(designGeneratorService.submitPrepaid(any(), any(), any(), any(), any(), anyInt()))
          .thenThrow(new IllegalStateException("queue down"));

      assertThatThrownBy(() -> fulfilment.startFree(USER, IMAGE, PRESET, null, "dev"))
          .isInstanceOf(IllegalStateException.class);

      verify(userRepository).restoreFreeManualGeneration(USER);
      verify(freeGenerationLimiter).release(USER);
    }
  }

  @Nested
  @DisplayName("startPaid")
  class StartPaid {

    @Test
    @DisplayName("the manual price is spent once and the task is submitted prepaid with that amount")
    void spendsTheManualPrice() {
      when(presetRepository.findBySlug(PRESET)).thenReturn(Optional.empty());
      when(imageGenerationTool.calculateManualGenerationCost(Resolution.RES_1K, false)).thenReturn(4);
      when(creditService.hasEnoughCredits(USER, 4)).thenReturn(true);
      when(creditService.spend(eq(USER), eq(4), isNull(), anyString())).thenReturn(true);
      when(designGeneratorService.submitPrepaid(USER, IMAGE, null, PRESET, Resolution.RES_1K, 4))
          .thenReturn(started());

      String taskId = fulfilment.startPaid(USER, IMAGE, PRESET, null, Resolution.RES_1K);

      assertThat(taskId).isEqualTo("task-1");
      verify(quotaValidator).validateResolution(USER, Resolution.RES_1K);
      verify(creditService).spend(eq(USER), eq(4), isNull(), anyString());
      verify(creditService, never()).grant(anyString(), anyInt(), anyString());
    }

    @Test
    @DisplayName("not enough credits: INSUFFICIENT_CREDITS and nothing is spent or started")
    void insufficientCredits() {
      when(presetRepository.findBySlug(PRESET)).thenReturn(Optional.empty());
      when(imageGenerationTool.calculateManualGenerationCost(Resolution.RES_1K, false)).thenReturn(4);
      when(creditService.hasEnoughCredits(USER, 4)).thenReturn(false);

      assertThatThrownBy(() -> fulfilment.startPaid(USER, IMAGE, PRESET, null, Resolution.RES_1K))
          .isInstanceOf(BusinessException.class)
          .hasFieldOrPropertyWithValue("code", ErrorCodes.INSUFFICIENT_CREDITS);
      verify(creditService, never()).spend(anyString(), anyInt(), any(), anyString());
      verify(designGeneratorService, never()).submitPrepaid(any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("if the task cannot be started the spent credits are refunded")
    void startFailureRefunds() {
      when(presetRepository.findBySlug(PRESET)).thenReturn(Optional.empty());
      when(imageGenerationTool.calculateManualGenerationCost(Resolution.RES_1K, false)).thenReturn(4);
      when(creditService.hasEnoughCredits(USER, 4)).thenReturn(true);
      when(creditService.spend(eq(USER), eq(4), isNull(), anyString())).thenReturn(true);
      when(designGeneratorService.submitPrepaid(any(), any(), any(), any(), any(), anyInt()))
          .thenThrow(new IllegalStateException("queue down"));

      assertThatThrownBy(() -> fulfilment.startPaid(USER, IMAGE, PRESET, null, Resolution.RES_1K))
          .isInstanceOf(IllegalStateException.class);

      verify(creditService).refund(eq(USER), eq(4), isNull(), anyString());
    }
  }
}
