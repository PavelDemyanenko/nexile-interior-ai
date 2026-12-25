package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Product;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.model.TaskStatus;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.ProductRepository;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.storage.StorageService;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Unit coverage for the atomic-claim and double-completion guards - the two
 * places this feature deliberately mirrors the send-list idempotency race
 * already found and fixed once in this codebase. True concurrent-thread races
 * need a real DB (integration test); what's tested here is the property the
 * whole design depends on: the service must trust and act on the repository's
 * reported row count, not re-derive state itself.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ManualGenerationService unit tests")
class ManualGenerationServiceTest {

  @Mock private UserRepository userRepository;
  @Mock private TaskRepository taskRepository;
  @Mock private PresetRepository presetRepository;
  @Mock private ProductRepository productRepository;
  @Mock private StorageService storageService;
  @Mock private NotificationManager notificationManager;
  @Mock private DesignGeneratorService designGeneratorService;
  @Mock private ImageGenerationTool imageGenerationTool;
  @Mock private CreditService creditService;
  @Mock private QuotaValidator quotaValidator;
  @Mock private ObjectMapper objectMapper;
  @Mock private FreeGenerationLimiter freeGenerationLimiter;
  @Mock private ManualTaskOperatorNotifier operatorNotifier;
  @Mock private PromptService promptService;

  @InjectMocks private ManualGenerationService service;

  private static final String USER_ID = "user-1";
  private static final String TASK_ID = "task-1";

  @Nested
  @DisplayName("claimFreeGeneration")
  class ClaimFreeGeneration {

    @Test
    @DisplayName("guest with no app_user row gets ACCOUNT_REQUIRED, not 'already used'")
    void guestWithoutAccountThrowsAccountRequired() {
      when(userRepository.existsByUserId(USER_ID)).thenReturn(false);

      assertThatThrownBy(() -> service.claimFreeGeneration(USER_ID, "img.jpg", "scandi", null))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.ACCOUNT_REQUIRED);

      verify(userRepository, never()).claimFreeManualGeneration(anyString());
      verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("0 rows updated by the atomic claim means already used - task is never created")
    void alreadyClaimedThrowsAlreadyUsed() {
      when(userRepository.existsByUserId(USER_ID)).thenReturn(true);
      when(userRepository.claimFreeManualGeneration(USER_ID)).thenReturn(0);

      assertThatThrownBy(() -> service.claimFreeGeneration(USER_ID, "img.jpg", "scandi", null))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.MANUAL_GENERATION_ALREADY_USED);

      verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("successful claim creates an AWAITING_OPERATOR task with mode left non-RELAX")
    void successCreatesAwaitingOperatorTask() {
      when(userRepository.existsByUserId(USER_ID)).thenReturn(true);
      when(userRepository.claimFreeManualGeneration(USER_ID)).thenReturn(1);
      when(taskRepository.save(any(DesignTask.class))).thenAnswer(inv -> inv.getArgument(0));

      String taskId = service.claimFreeGeneration(USER_ID, "img.jpg", "scandi", "add a fireplace");

      assertThat(taskId).isNotBlank();

      ArgumentCaptor<DesignTask> captor = ArgumentCaptor.forClass(DesignTask.class);
      verify(taskRepository).save(captor.capture());
      DesignTask saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(TaskStatus.AWAITING_OPERATOR);
      assertThat(saved.getMode()).isNotEqualTo(GenerationMode.RELAX);
      assertThat(saved.getUserId()).isEqualTo(USER_ID);
      assertThat(saved.getCustomPrompt()).isEqualTo("add a fireplace");

      verify(notificationManager).notifyProgress(eq(taskId), eq(TaskStatus.AWAITING_OPERATOR.name()), eq(0), anyString());
    }
  }

  @Nested
  @DisplayName("claimPaidManualGeneration")
  class ClaimPaidManualGeneration {

    @Test
    @DisplayName("a resolution the user's plan doesn't allow (e.g. 4K) is rejected before any credit check or spend")
    void disallowedResolutionRejectedBeforeCredits() {
      doThrow(new BusinessException("Your plan does not support 4K resolution", ErrorCodes.RESOLUTION_NOT_ALLOWED))
          .when(quotaValidator).validateResolution(USER_ID, Resolution.RES_4K);

      assertThatThrownBy(() -> service.claimPaidManualGeneration(
              USER_ID, "img.jpg", "scandi", null, Resolution.RES_4K))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.RESOLUTION_NOT_ALLOWED);

      verify(creditService, never()).hasEnoughCredits(anyString(), org.mockito.ArgumentMatchers.anyInt());
      verify(creditService, never()).spend(anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString(), anyString());
      verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("insufficient credits throws before any task is created or spend attempted")
    void insufficientCreditsThrows() {
      when(imageGenerationTool.calculateManualGenerationCost(Resolution.RES_2K, false)).thenReturn(50);
      when(creditService.hasEnoughCredits(USER_ID, 50)).thenReturn(false);

      assertThatThrownBy(() -> service.claimPaidManualGeneration(
              USER_ID, "img.jpg", "scandi", null, Resolution.RES_2K))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.INSUFFICIENT_CREDITS);

      verify(creditService, never()).spend(anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString(), anyString());
      verify(taskRepository, never()).save(any());
    }

    @Test
    @DisplayName("successful claim spends credits upfront and creates an AWAITING_OPERATOR task with creditsSpent set")
    void successSpendsAndCreatesTask() {
      when(imageGenerationTool.calculateManualGenerationCost(Resolution.RES_2K, false)).thenReturn(50);
      when(creditService.hasEnoughCredits(USER_ID, 50)).thenReturn(true);
      when(creditService.spend(eq(USER_ID), eq(50), anyString(), anyString())).thenReturn(true);
      when(taskRepository.save(any(DesignTask.class))).thenAnswer(inv -> inv.getArgument(0));

      String taskId = service.claimPaidManualGeneration(
          USER_ID, "img.jpg", "scandi", "add a fireplace", Resolution.RES_2K);

      assertThat(taskId).isNotBlank();

      ArgumentCaptor<DesignTask> captor = ArgumentCaptor.forClass(DesignTask.class);
      verify(taskRepository).save(captor.capture());
      DesignTask saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(TaskStatus.AWAITING_OPERATOR);
      assertThat(saved.getMode()).isNotEqualTo(GenerationMode.RELAX);
      assertThat(saved.getResolution()).isEqualTo(Resolution.RES_2K);
      assertThat(saved.getCreditsSpent()).isEqualTo(50);

      verify(notificationManager).notifyProgress(eq(taskId), eq(TaskStatus.AWAITING_OPERATOR.name()), eq(0), anyString());
    }

    @Test
    @DisplayName("a spend() race after the pre-check throws and rolls back - no task row persisted")
    void spendRaceThrowsAfterPrecheckPasses() {
      when(imageGenerationTool.calculateManualGenerationCost(Resolution.RES_1K, false)).thenReturn(30);
      when(creditService.hasEnoughCredits(USER_ID, 30)).thenReturn(true);
      when(creditService.spend(eq(USER_ID), eq(30), anyString(), anyString())).thenReturn(false);

      assertThatThrownBy(() -> service.claimPaidManualGeneration(
              USER_ID, "img.jpg", null, null, Resolution.RES_1K))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.INSUFFICIENT_CREDITS);

      verify(taskRepository, never()).save(any());
    }
  }

  @Nested
  @DisplayName("completeManualTask")
  class CompleteManualTask {

    @Test
    @DisplayName("second concurrent complete() call loses the race and never touches the task")
    void doubleCompleteIsRejected() {
      when(taskRepository.updateStatusIfCurrent(TASK_ID, TaskStatus.AWAITING_OPERATOR, TaskStatus.COMPLETED))
          .thenReturn(0);

      assertThatThrownBy(() -> service.completeManualTask(TASK_ID, "final.jpg", null, null, null, null, null, null))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.MANUAL_TASK_ALREADY_RESOLVED);

      verify(taskRepository, never()).findByTaskId(anyString());
      verify(designGeneratorService, never()).notifyBatchCompleted(anyString(), anyString(), any());
    }

    @Test
    @DisplayName("winner of the race saves the result and calls notifyBatchCompleted (not plain notifyCompletion)")
    void successNotifiesBatchCompleted() {
      DesignTask task = DesignTask.builder().taskId(TASK_ID).userId(USER_ID).status(TaskStatus.AWAITING_OPERATOR).build();
      when(taskRepository.updateStatusIfCurrent(TASK_ID, TaskStatus.AWAITING_OPERATOR, TaskStatus.COMPLETED))
          .thenReturn(1);
      when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));

      service.completeManualTask(TASK_ID, "final.jpg", "desc", "Скандинавский", "Уютный", null, null, null);

      verify(taskRepository).save(task);
      assertThat(task.getFinalImagePath()).isEqualTo("final.jpg");
      assertThat(task.getDescription()).isEqualTo("desc");
      verify(designGeneratorService).notifyBatchCompleted(TASK_ID, "final.jpg", task);
    }

    @Test
    @DisplayName("resolves given productIds against the catalog and attaches only the ones that exist")
    void attachesResolvedProducts() throws com.fasterxml.jackson.core.JsonProcessingException {
      DesignTask task = DesignTask.builder().taskId(TASK_ID).userId(USER_ID).status(TaskStatus.AWAITING_OPERATOR).build();
      when(taskRepository.updateStatusIfCurrent(TASK_ID, TaskStatus.AWAITING_OPERATOR, TaskStatus.COMPLETED))
          .thenReturn(1);
      when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));
      Product sofa = Product.builder().productId("sofa-1").name("Диван").build();
      when(productRepository.findByProductId("sofa-1")).thenReturn(Optional.of(sofa));
      when(productRepository.findByProductId("missing")).thenReturn(Optional.empty());
      when(objectMapper.writeValueAsString(any())).thenReturn("[{\"productId\":\"sofa-1\"}]");

      service.completeManualTask(
          TASK_ID, "final.jpg", null, null, null, null, null, java.util.List.of("sofa-1", "missing"));

      ArgumentCaptor<Object> jsonInputCaptor = ArgumentCaptor.forClass(Object.class);
      verify(objectMapper).writeValueAsString(jsonInputCaptor.capture());
      @SuppressWarnings("unchecked")
      java.util.List<Product> serialized = (java.util.List<Product>) jsonInputCaptor.getValue();
      assertThat(serialized).extracting(Product::getProductId).containsExactly("sofa-1");
      assertThat(task.getProductsJson()).isEqualTo("[{\"productId\":\"sofa-1\"}]");

      // Email sending is NotificationManager's job now (triggered via notifyBatchCompleted
      // below) - this service only resolves/persists the attached products.
      verify(designGeneratorService).notifyBatchCompleted(TASK_ID, "final.jpg", task);
    }
  }

  @Nested
  @DisplayName("rejectManualTask")
  class RejectManualTask {

    @Test
    @DisplayName("reject restores the user's free-generation right")
    void rejectRestoresRight() {
      DesignTask task = DesignTask.builder().taskId(TASK_ID).userId(USER_ID).status(TaskStatus.AWAITING_OPERATOR).build();
      when(taskRepository.updateStatusIfCurrent(TASK_ID, TaskStatus.AWAITING_OPERATOR, TaskStatus.FAILED))
          .thenReturn(1);
      when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));

      service.rejectManualTask(TASK_ID, "photo too dark");

      verify(designGeneratorService).notifyBatchFailed(TASK_ID, "photo too dark");
      verify(userRepository, times(1)).restoreFreeManualGeneration(USER_ID);
      verify(creditService, never()).refund(anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString(), anyString());
      assertThat(task.getError()).isEqualTo("photo too dark");
    }

    @Test
    @DisplayName("rejecting a paid task refunds credits instead of restoring the free-claim flag")
    void rejectPaidTaskRefundsCredits() {
      DesignTask task = DesignTask.builder()
          .taskId(TASK_ID).userId(USER_ID).status(TaskStatus.AWAITING_OPERATOR).creditsSpent(50).build();
      when(taskRepository.updateStatusIfCurrent(TASK_ID, TaskStatus.AWAITING_OPERATOR, TaskStatus.FAILED))
          .thenReturn(1);
      when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(task));

      service.rejectManualTask(TASK_ID, "operator declined");

      verify(designGeneratorService).notifyBatchFailed(TASK_ID, "operator declined");
      verify(creditService).refund(USER_ID, 50, TASK_ID, "Manual generation rejected: " + TASK_ID);
      verify(userRepository, never()).restoreFreeManualGeneration(anyString());
    }

    @Test
    @DisplayName("double reject/complete race is rejected the same way as complete()")
    void doubleRejectIsRejected() {
      when(taskRepository.updateStatusIfCurrent(TASK_ID, TaskStatus.AWAITING_OPERATOR, TaskStatus.FAILED))
          .thenReturn(0);

      assertThatThrownBy(() -> service.rejectManualTask(TASK_ID, "too late"))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getCode())
          .isEqualTo(ErrorCodes.MANUAL_TASK_ALREADY_RESOLVED);

      verify(userRepository, never()).restoreFreeManualGeneration(anyString());
    }
  }

  @Test
  @DisplayName("isEligible is false for a user who already claimed, true otherwise, false for a guest with no row")
  void isEligibleReflectsClaimState() {
    when(userRepository.findByUserId("claimed")).thenReturn(
        Optional.of(com.designgen.domain.model.User.builder()
            .userId("claimed").freeManualGenerationClaimedAt(java.time.LocalDateTime.now()).build()));
    when(userRepository.findByUserId("fresh")).thenReturn(
        Optional.of(com.designgen.domain.model.User.builder().userId("fresh").build()));
    when(userRepository.findByUserId("guest-x")).thenReturn(Optional.empty());

    assertThat(service.isEligible("claimed")).isFalse();
    assertThat(service.isEligible("fresh")).isTrue();
    assertThat(service.isEligible("guest-x")).isFalse();
  }
}
