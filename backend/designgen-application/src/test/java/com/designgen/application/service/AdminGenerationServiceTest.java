package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.service.AdminGenerationService.Kind;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.TaskStatus;

@DisplayName("AdminGenerationService.kindOf: how a generation was produced")
class AdminGenerationServiceTest {

  private DesignTask task(GenerationMode mode, TaskStatus status, Integer credits, boolean prepaid, String finalPath) {
    DesignTask t = DesignTask.builder().taskId("t").userId("u").mode(mode).status(status)
        .creditsSpent(credits).finalImagePath(finalPath).build();
    if (prepaid) {
      t.addMetadata(PrepaidTaskSettlement.PREPAID_KEY, "true");
    }
    return t;
  }

  @Test
  @DisplayName("a regular FAST task and a RELAX task")
  void regular() {
    assertThat(AdminGenerationService.kindOf(task(GenerationMode.FAST, TaskStatus.COMPLETED, null, false, "generated/a.png")))
        .isEqualTo(Kind.FAST);
    assertThat(AdminGenerationService.kindOf(task(GenerationMode.RELAX, TaskStatus.RELAX, null, false, null)))
        .isEqualTo(Kind.RELAX);
  }

  @Test
  @DisplayName("a prepaid (manual fulfilled by the AI) task is a manual one: free without credits, economy with")
  void autoFulfilledManual() {
    assertThat(AdminGenerationService.kindOf(task(GenerationMode.FAST, TaskStatus.COMPLETED, null, true, "generated/a.png")))
        .isEqualTo(Kind.FREE_MANUAL);
    assertThat(AdminGenerationService.kindOf(task(GenerationMode.FAST, TaskStatus.COMPLETED, 5, true, "generated/a.png")))
        .isEqualTo(Kind.ECONOMY_MANUAL);
  }

  @Test
  @DisplayName("operator-fulfilled manual tasks (no mode): waiting, free-completed and paid")
  void operatorManual() {
    assertThat(AdminGenerationService.kindOf(task(null, TaskStatus.AWAITING_OPERATOR, null, false, null)))
        .isEqualTo(Kind.FREE_MANUAL);
    assertThat(AdminGenerationService.kindOf(task(null, TaskStatus.AWAITING_OPERATOR, 4, false, null)))
        .isEqualTo(Kind.ECONOMY_MANUAL);
    assertThat(AdminGenerationService.kindOf(task(null, TaskStatus.COMPLETED, null, false, "manual-results/x/2026/y.png")))
        .isEqualTo(Kind.FREE_MANUAL);
    assertThat(AdminGenerationService.kindOf(task(null, TaskStatus.COMPLETED, 4, false, "manual-results/x/2026/y.png")))
        .isEqualTo(Kind.ECONOMY_MANUAL);
  }
}
