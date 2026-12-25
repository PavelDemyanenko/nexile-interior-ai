package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.storage.StorageService;
import com.designgen.shared.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@DisplayName("AdminGenerationService.retryWithAi")
class AdminGenerationRetryTest {

  @Mock private TaskRepository taskRepository;
  @Mock private UserRepository userRepository;
  @Mock private PresetRepository presetRepository;
  @Mock private StorageService storageService;
  @Mock private ObjectMapper objectMapper;
  @Mock private CreditService creditService;
  @Mock private DesignGeneratorService designGeneratorService;
  @Mock private ThumbnailService thumbnailService;

  @InjectMocks private AdminGenerationService service;

  private DesignTask task(TaskStatus status, Integer credits, boolean prepaid, GenerationMode mode) {
    DesignTask t = DesignTask.builder().taskId("t-1").userId("u-1").status(status).creditsSpent(credits)
        .mode(mode).error("boom").errorCode("PROC_3005").build();
    if (prepaid) {
      t.addMetadata(PrepaidTaskSettlement.PREPAID_KEY, "true");
    }
    when(taskRepository.findByTaskId("t-1")).thenReturn(Optional.of(t));
    return t;
  }

  @Test
  @DisplayName("a free task that waits for an operator: no credits and no claim, becomes a prepaid PENDING task and is requeued")
  void awaitingOperatorFree() {
    DesignTask t = task(TaskStatus.AWAITING_OPERATOR, null, false, null);

    assertThat(service.retryWithAi("t-1")).isEqualTo("t-1");

    assertThat(t.getStatus()).isEqualTo(TaskStatus.PENDING);
    assertThat(t.getError()).isNull();
    assertThat(PrepaidTaskSettlement.isPrepaid(t)).isTrue();
    verify(userRepository, never()).claimFreeManualGeneration(anyString());
    verify(creditService, never()).spend(anyString(), anyInt(), any(), anyString());
    verify(taskRepository).save(t);
    verify(designGeneratorService).requeue(t);
  }

  @Test
  @DisplayName("a failed free prepaid task: the free right the failure restored is taken again")
  void failedFreePrepaid() {
    DesignTask t = task(TaskStatus.FAILED, null, true, GenerationMode.FAST);

    service.retryWithAi("t-1");

    verify(userRepository).claimFreeManualGeneration("u-1");
    verify(designGeneratorService).requeue(t);
    assertThat(t.getStatus()).isEqualTo(TaskStatus.PENDING);
  }

  @Test
  @DisplayName("a failed paid prepaid task: the refunded price is spent again; without enough credits nothing is requeued")
  void failedPaidPrepaid() {
    DesignTask t = task(TaskStatus.FAILED, 4, true, GenerationMode.FAST);
    when(creditService.spend(eq("u-1"), eq(4), eq("t-1"), anyString())).thenReturn(false);

    assertThatThrownBy(() -> service.retryWithAi("t-1")).isInstanceOf(BusinessException.class);

    verify(designGeneratorService, never()).requeue(any());
    assertThat(t.getStatus()).isEqualTo(TaskStatus.FAILED);
  }

  @Test
  @DisplayName("an operator-waiting paid task is not charged again")
  void awaitingOperatorPaid() {
    DesignTask t = task(TaskStatus.AWAITING_OPERATOR, 4, false, null);

    service.retryWithAi("t-1");

    verify(creditService, never()).spend(anyString(), anyInt(), any(), anyString());
    verify(designGeneratorService).requeue(t);
  }

  @Test
  @DisplayName("completed tasks and failed regular AI generations are refused")
  void refused() {
    task(TaskStatus.COMPLETED, null, false, GenerationMode.FAST);
    assertThatThrownBy(() -> service.retryWithAi("t-1")).isInstanceOf(BusinessException.class);

    org.mockito.Mockito.reset(taskRepository);
    task(TaskStatus.FAILED, null, false, GenerationMode.FAST);
    assertThatThrownBy(() -> service.retryWithAi("t-1")).isInstanceOf(BusinessException.class);
    verify(designGeneratorService, never()).requeue(any());
  }
}
