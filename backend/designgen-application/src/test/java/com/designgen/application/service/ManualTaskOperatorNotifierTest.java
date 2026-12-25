package com.designgen.application.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.OperatorTaskEmailData;

@ExtendWith(MockitoExtension.class)
class ManualTaskOperatorNotifierTest {

  @Mock private ObjectProvider<EmailService> emailServiceProvider;
  @Mock private EmailService emailService;

  private DesignTask paidTask() {
    return DesignTask.builder()
        .taskId("task-1").presetSlug("scandinavian").resolution(Resolution.RES_1K).creditsSpent(6).build();
  }

  @Test
  void sendsNothingWhenNoRecipientIsConfigured() throws Exception {
    ManualTaskOperatorNotifier notifier = new ManualTaskOperatorNotifier(emailServiceProvider, "", "");

    notifier.taskAwaitingOperator(paidTask(), true);

    Thread.sleep(150);
    verify(emailService, never()).sendOperatorTaskEmail(any(), any());
  }

  @Test
  void sendsToEveryConfiguredRecipientOutsideATransaction() {
    when(emailServiceProvider.getIfAvailable()).thenReturn(emailService);
    ManualTaskOperatorNotifier notifier =
        new ManualTaskOperatorNotifier(emailServiceProvider, " a@x.test , b@x.test ,,", "https://admin.test");

    notifier.taskAwaitingOperator(paidTask(), true);

    ArgumentCaptor<OperatorTaskEmailData> data = ArgumentCaptor.forClass(OperatorTaskEmailData.class);
    verify(emailService, timeout(2000)).sendOperatorTaskEmail(eq("a@x.test"), data.capture());
    verify(emailService, timeout(2000)).sendOperatorTaskEmail(eq("b@x.test"), any());
    assertEquals("task-1", data.getValue().taskId());
    assertTrue(data.getValue().paid());
    assertEquals("RES_1K", data.getValue().resolution());
    assertEquals(6, data.getValue().creditsSpent());
    assertEquals("https://admin.test", data.getValue().adminUrl());
  }

  @Test
  void aFailingMailServerDoesNotPropagateAndDoesNotStopTheOtherRecipients() {
    when(emailServiceProvider.getIfAvailable()).thenReturn(emailService);
    doThrow(new RuntimeException("Authentication failed"))
        .when(emailService).sendOperatorTaskEmail(eq("a@x.test"), any());
    ManualTaskOperatorNotifier notifier =
        new ManualTaskOperatorNotifier(emailServiceProvider, "a@x.test,b@x.test", "");

    notifier.taskAwaitingOperator(paidTask(), false);

    verify(emailService, timeout(2000)).sendOperatorTaskEmail(eq("b@x.test"), any());
  }

  @Test
  void insideATransactionTheMailWaitsForTheCommit() throws Exception {
    when(emailServiceProvider.getIfAvailable()).thenReturn(emailService);
    ManualTaskOperatorNotifier notifier = new ManualTaskOperatorNotifier(emailServiceProvider, "a@x.test", "");

    TransactionSynchronizationManager.initSynchronization();
    try {
      notifier.taskAwaitingOperator(paidTask(), true);
      Thread.sleep(150);
      verify(emailService, never()).sendOperatorTaskEmail(any(), any());

      assertFalse(TransactionSynchronizationManager.getSynchronizations().isEmpty());
      for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
        s.afterCommit();
      }
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }

    verify(emailService, timeout(2000)).sendOperatorTaskEmail(eq("a@x.test"), any());
  }

  @Test
  void aRolledBackTransactionSendsNothing() throws Exception {
    ManualTaskOperatorNotifier notifier = new ManualTaskOperatorNotifier(emailServiceProvider, "a@x.test", "");

    TransactionSynchronizationManager.initSynchronization();
    try {
      notifier.taskAwaitingOperator(paidTask(), true);
      // rollback: afterCommit is never called, only afterCompletion(STATUS_ROLLED_BACK)
      for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
        s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }

    Thread.sleep(150);
    verify(emailService, never()).sendOperatorTaskEmail(any(), any());
  }
}
