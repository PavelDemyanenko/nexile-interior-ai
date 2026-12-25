package com.designgen.application.service;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.designgen.domain.model.DesignTask;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.OperatorTaskEmailData;

import lombok.extern.slf4j.Slf4j;

/**
 * Emails the operator when a manual generation lands in {@code AWAITING_OPERATOR}, so nobody has to poll
 * the admin console. Off unless {@code operator.notify.email} (comma-separated) is set.
 *
 * <p>Best effort by design: the mail is sent <b>after the claim's transaction commits</b> (a rolled back claim
 * sends nothing) and on its own thread (a slow or dead mail server never delays the user's request); any failure is
 * only logged and never reaches the user.
 */
@Slf4j
@Component
public class ManualTaskOperatorNotifier {

  private final ObjectProvider<EmailService> emailServiceProvider;
  private final List<String> recipients;
  private final String adminUrl;
  private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "operator-notify");
    t.setDaemon(true);
    return t;
  });

  public ManualTaskOperatorNotifier(
      ObjectProvider<EmailService> emailServiceProvider,
      @Value("${operator.notify.email:}") String recipients,
      @Value("${operator.notify.admin-url:}") String adminUrl) {
    this.emailServiceProvider = emailServiceProvider;
    this.recipients = Arrays.stream(recipients.split(","))
        .map(String::trim).filter(s -> !s.isEmpty()).toList();
    this.adminUrl = adminUrl;
    if (this.recipients.isEmpty()) {
      log.info("Operator notifications are off (operator.notify.email is not set)");
    } else {
      log.info("Operator notifications go to {} address(es)", this.recipients.size());
    }
  }

  /** Call from inside the claim's transaction; the mail is sent only if that transaction commits. */
  public void taskAwaitingOperator(DesignTask task, boolean paid) {
    if (recipients.isEmpty()) {
      return;
    }
    OperatorTaskEmailData data = new OperatorTaskEmailData(
        task.getTaskId(), paid, task.getPresetSlug(),
        task.getResolution() != null ? task.getResolution().name() : null,
        task.getCreditsSpent(), adminUrl);
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          submit(data);
        }
      });
    } else {
      submit(data);
    }
  }

  private void submit(OperatorTaskEmailData data) {
    executor.execute(() -> {
      EmailService emailService = emailServiceProvider.getIfAvailable();
      if (emailService == null) {
        return;
      }
      for (String to : recipients) {
        try {
          emailService.sendOperatorTaskEmail(to, data);
        } catch (RuntimeException e) {
          log.warn("Failed to notify the operator about task {}: {}", data.taskId(), e.getMessage());
        }
      }
    });
  }

  @PreDestroy
  void shutdown() {
    executor.shutdown();
  }
}
