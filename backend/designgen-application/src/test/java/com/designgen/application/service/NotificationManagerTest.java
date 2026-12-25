package com.designgen.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.DeviceToken;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.mail.DesignCompletedEmailData;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.MarketingEmailData;
import com.designgen.infrastructure.push.PushMessage;
import com.designgen.infrastructure.push.PushService;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Covers the notification-preference gates added to {@link NotificationManager}: email
 * (automatic completion send respects it, an explicit resend "Список на почту" always goes
 * through regardless - that's the whole point of still offering it to an opted-out account),
 * marketing email (always gated, no resend exception), and push (same shape as email, plus
 * dead-token cleanup on a failed send).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationManager notification preferences")
class NotificationManagerTest {

  @Mock private ObjectProvider<ProgressNotifier> progressNotifierProvider;
  @Mock private GalleryService galleryService;
  @Mock private ObjectProvider<EmailService> emailServiceProvider;
  @Mock private EmailService emailService;
  @Mock private TaskRepository taskRepository;
  @Mock private UserRepository userRepository;
  @Mock private NotificationService notificationService;
  @Mock private ObjectMapper objectMapper;
  @Mock private DesignPdfService designPdfService;
  @Mock private ObjectProvider<PushService> pushServiceProvider;
  @Mock private PushService pushService;
  @Mock private DeviceTokenService deviceTokenService;

  private NotificationManager notificationManager;

  private static final String TASK_ID = "task-1";
  private static final String USER_ID = "user-1";

  @BeforeEach
  void setUp() {
    notificationManager = new NotificationManager(
        progressNotifierProvider, galleryService, emailServiceProvider,
        taskRepository, userRepository, notificationService, objectMapper, designPdfService,
        pushServiceProvider, deviceTokenService);
    lenient().when(emailServiceProvider.getIfAvailable()).thenReturn(emailService);
    lenient().when(progressNotifierProvider.getIfAvailable()).thenReturn(null);
    lenient().when(pushServiceProvider.getIfAvailable()).thenReturn(pushService);
    lenient().when(deviceTokenService.getTokensForUser(anyString())).thenReturn(List.of());
  }

  private DesignTask taskFor(String userId) {
    return DesignTask.builder().taskId(TASK_ID).userId(userId).build();
  }

  @Test
  @DisplayName("automatic completion send is skipped when the account disabled email notifications")
  void automaticSendSkippedWhenDisabled() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").emailNotificationsEnabled(false).build()));

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    verify(emailService, never()).sendDesignCompletedEmail(anyString(), any(DesignCompletedEmailData.class));
  }

  @Test
  @DisplayName("automatic completion send goes out when notifications are enabled (default)")
  void automaticSendGoesOutWhenEnabled() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").emailNotificationsEnabled(true).build()));

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    verify(emailService).sendDesignCompletedEmail(eq("u@example.com"), any(DesignCompletedEmailData.class));
  }

  @Test
  @DisplayName("explicit resend always sends, even for an account with notifications disabled")
  void resendAlwaysSendsRegardlessOfPreference() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").emailNotificationsEnabled(false).build()));

    notificationManager.resendDesignCompletedEmail(TASK_ID, "override@example.com");

    verify(emailService).sendDesignCompletedEmail(eq("override@example.com"), any(DesignCompletedEmailData.class));
  }

  @Test
  @DisplayName("with a website configured the email's open-project link is an https page, not a custom-scheme link")
  void openProjectLinkIsHttpsWhenWebsiteConfigured() {
    ReflectionTestUtils.setField(notificationManager, "openLinkBaseUrl", "https://site.test/");
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").emailNotificationsEnabled(true).build()));

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    ArgumentCaptor<DesignCompletedEmailData> data = ArgumentCaptor.forClass(DesignCompletedEmailData.class);
    verify(emailService).sendDesignCompletedEmail(eq("u@example.com"), data.capture());
    assertEquals("https://site.test/open/task/" + TASK_ID, data.getValue().getResultUrl());
  }

  @Test
  @DisplayName("without a website the link stays the app's deep link")
  void openProjectLinkIsDeepLinkByDefault() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").emailNotificationsEnabled(true).build()));

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    ArgumentCaptor<DesignCompletedEmailData> data = ArgumentCaptor.forClass(DesignCompletedEmailData.class);
    verify(emailService).sendDesignCompletedEmail(eq("u@example.com"), data.capture());
    assertEquals("interiorai://task/" + TASK_ID + "/result", data.getValue().getResultUrl());
  }

  @Test
  @DisplayName("guest task (no app_user row) is unaffected by the preference gate")
  void guestTaskUnaffectedByGate() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor("guest-x")));
    when(userRepository.findByUserId("guest-x")).thenReturn(Optional.empty());

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    // No app_user row -> no email address to resolve either -> no send, but not because of the
    // preference gate specifically (the gate's `user != null` guard doesn't apply to guests).
    verify(emailService, never()).sendDesignCompletedEmail(anyString(), any(DesignCompletedEmailData.class));
  }

  @Test
  @DisplayName("push is skipped when the account disabled push notifications")
  void pushSkippedWhenDisabled() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").pushNotificationsEnabled(false).build()));

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    verify(pushService, never()).sendToToken(anyString(), anyString(), any(PushMessage.class));
  }

  @Test
  @DisplayName("push is skipped when the account has no registered devices")
  void pushSkippedWhenNoTokens() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").pushNotificationsEnabled(true).build()));
    when(deviceTokenService.getTokensForUser(USER_ID)).thenReturn(List.of());

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    verify(pushService, never()).sendToToken(anyString(), anyString(), any(PushMessage.class));
  }

  @Test
  @DisplayName("push is sent to every registered device when enabled")
  void pushSentWhenEnabledAndTokenExists() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").pushNotificationsEnabled(true).build()));
    DeviceToken token = DeviceToken.builder().token("tok-1").platform("ANDROID").userId(USER_ID).build();
    when(deviceTokenService.getTokensForUser(USER_ID)).thenReturn(List.of(token));
    when(pushService.sendToToken(eq("tok-1"), eq("ANDROID"), any(PushMessage.class))).thenReturn(true);

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    verify(pushService).sendToToken(eq("tok-1"), eq("ANDROID"), any(PushMessage.class));
    verify(deviceTokenService, never()).unregisterToken(anyString(), anyString());
  }

  @Test
  @DisplayName("a dead token is unregistered when the send reports it invalid")
  void deadTokenIsUnregisteredOnFailedSend() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").pushNotificationsEnabled(true).build()));
    DeviceToken token = DeviceToken.builder().token("dead-tok").platform("IOS").userId(USER_ID).build();
    when(deviceTokenService.getTokensForUser(USER_ID)).thenReturn(List.of(token));
    when(pushService.sendToToken(eq("dead-tok"), eq("IOS"), any(PushMessage.class))).thenReturn(false);

    notificationManager.notifyCompletion(TASK_ID, "final.jpg");

    verify(deviceTokenService).unregisterToken(USER_ID, "dead-tok");
  }

  @Test
  @DisplayName("push is also sent on a failure event")
  void pushSentOnFailureEvent() {
    when(taskRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(taskFor(USER_ID)));
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").pushNotificationsEnabled(true).build()));
    DeviceToken token = DeviceToken.builder().token("tok-1").platform("ANDROID").userId(USER_ID).build();
    when(deviceTokenService.getTokensForUser(USER_ID)).thenReturn(List.of(token));
    when(pushService.sendToToken(anyString(), anyString(), any(PushMessage.class))).thenReturn(true);

    notificationManager.notifyFailure(TASK_ID, "boom");

    verify(pushService, times(1)).sendToToken(eq("tok-1"), eq("ANDROID"), any(PushMessage.class));
  }

  @Test
  @DisplayName("marketing email is skipped for an account that hasn't opted in")
  void marketingEmailSkippedWhenNotOptedIn() {
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").marketingEmailsEnabled(false).build()));

    boolean sent = notificationManager.sendMarketingEmail(USER_ID, MarketingEmailData.builder().subject("s").build());

    assertFalse(sent);
    verify(emailService, never()).sendMarketingEmail(anyString(), any(MarketingEmailData.class));
  }

  @Test
  @DisplayName("marketing email sends when the account has opted in")
  void marketingEmailSendsWhenOptedIn() {
    when(userRepository.findByUserId(USER_ID)).thenReturn(
        Optional.of(User.builder().userId(USER_ID).email("u@example.com").marketingEmailsEnabled(true).build()));
    MarketingEmailData data = MarketingEmailData.builder().subject("s").build();

    boolean sent = notificationManager.sendMarketingEmail(USER_ID, data);

    assertTrue(sent);
    verify(emailService).sendMarketingEmail("u@example.com", data);
  }

  @Test
  @DisplayName("marketing email is skipped for a nonexistent user")
  void marketingEmailSkippedForUnknownUser() {
    when(userRepository.findByUserId("nobody")).thenReturn(Optional.empty());

    boolean sent = notificationManager.sendMarketingEmail("nobody", MarketingEmailData.builder().subject("s").build());

    assertFalse(sent);
    verify(emailService, never()).sendMarketingEmail(anyString(), any(MarketingEmailData.class));
  }
}
