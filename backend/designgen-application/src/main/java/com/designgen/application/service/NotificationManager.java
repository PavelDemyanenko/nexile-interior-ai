package com.designgen.application.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.DesignTask;
import com.designgen.domain.model.DeviceToken;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.TaskRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.mail.DesignCompletedEmailData;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.MarketingEmailData;
import com.designgen.infrastructure.mail.ProductListItem;
import com.designgen.infrastructure.push.PushMessage;
import com.designgen.infrastructure.push.PushService;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationManager {

  private final ObjectProvider<ProgressNotifier> progressNotifierProvider;
  private final GalleryService galleryService;
  private final ObjectProvider<EmailService> emailServiceProvider;
  private final TaskRepository taskRepository;
  private final UserRepository userRepository;
  private final NotificationService notificationService;
  private final ObjectMapper objectMapper;
  private final DesignPdfService designPdfService;
  private final ObjectProvider<PushService> pushServiceProvider;
  private final DeviceTokenService deviceTokenService;

  /**
   * Website that hosts {@code /open/task/{id}}, the https page the email's "Открыть проект" button points at (mail apps
   * do not open custom-scheme links; that page hands over to the app). Blank = link straight to the app's deep link.
   */
  @Value("${email.open-link-base-url:}")
  private String openLinkBaseUrl;

  public void notifyProgress(String taskId, String status, int progress, String message) {
    ProgressNotifier notifier = progressNotifierProvider.getIfAvailable();
    if (notifier != null) {
      try {
        notifier.notifyProgress(taskId, status, progress, message);
      } catch (Exception e) {
        log.warn("Failed to send progress notification for task: {}", taskId, e);
      }
    }
  }

  public void notifyCompletion(String taskId, String finalImagePath) {
    ProgressNotifier notifier = progressNotifierProvider.getIfAvailable();
    if (notifier != null) {
      try {
        notifier.notifyCompletion(taskId, finalImagePath);
      } catch (Exception e) {
        log.warn("Failed to send completion notification for task: {}", taskId, e);
      }
    }
    sendCombinedDesignEmail(taskId, null, true);
    createDesignNotification(
        taskId, "DESIGN_COMPLETED", "Дизайн готов", "Ваш новый дизайн интерьера готов", finalImagePath);
    sendPushNotification(
        taskId, "DESIGN_COMPLETED", "Дизайн готов", "Ваш новый дизайн интерьера готов");
  }

  public void notifyFailure(String taskId, String error) {
    ProgressNotifier notifier = progressNotifierProvider.getIfAvailable();
    if (notifier != null) {
      try {
        notifier.notifyFailure(taskId, error);
      } catch (Exception e) {
        log.warn("Failed to send failure notification for task: {}", taskId, e);
      }
    }
    createDesignNotification(
        taskId, "DESIGN_FAILED", "Не удалось создать дизайн",
        "Произошла ошибка при генерации. Попробуйте ещё раз.", null);
    sendPushNotification(
        taskId, "DESIGN_FAILED", "Не удалось создать дизайн",
        "Произошла ошибка при генерации. Попробуйте ещё раз.");
  }

  private void createDesignNotification(
      String taskId, String type, String title, String message, String imagePath) {
    try {
      DesignTask task = taskRepository.findByTaskId(taskId).orElse(null);
      if (task == null || task.getUserId() == null) {
        return;
      }
      notificationService.createNotification(task.getUserId(), taskId, type, title, message, imagePath);
    } catch (Exception e) {
      log.warn("Failed to create notification for task: {}", taskId, e);
    }
  }

  /**
   * Sends a push notification for a completion/failure event - covers the same two events as
   * {@link #createDesignNotification} (design completed/failed), gated on
   * {@code pushNotificationsEnabled} (transactional preference, no "explicit resend" exception,
   * since there's no manual push-resend action). Sends to every registered device for the
   * account; a device whose token has gone dead (uninstalled app, etc.) is unregistered so it
   * isn't retried on the next event.
   */
  private void sendPushNotification(String taskId, String type, String title, String body) {
    PushService pushService = pushServiceProvider.getIfAvailable();
    if (pushService == null) {
      return;
    }
    try {
      DesignTask task = taskRepository.findByTaskId(taskId).orElse(null);
      if (task == null || task.getUserId() == null) {
        return;
      }
      User user = userRepository.findByUserId(task.getUserId()).orElse(null);
      if (user == null || !Boolean.TRUE.equals(user.getPushNotificationsEnabled())) {
        return;
      }
      List<DeviceToken> tokens = deviceTokenService.getTokensForUser(user.getUserId());
      if (tokens.isEmpty()) {
        return;
      }
      Map<String, String> data = Map.of("taskId", taskId, "type", type);
      PushMessage message = PushMessage.builder().title(title).body(body).data(data).build();
      for (DeviceToken deviceToken : tokens) {
        boolean sent = pushService.sendToToken(deviceToken.getToken(), deviceToken.getPlatform(), message);
        if (!sent) {
          deviceTokenService.unregisterToken(user.getUserId(), deviceToken.getToken());
        }
      }
    } catch (Exception e) {
      log.warn("Failed to send push notification for task: {}", taskId, e);
    }
  }

  public void notifyBatchCompleted(String taskId, String finalImagePath, DesignTask task) {
    log.info("Batch generation completed for task: {}, image: {}", taskId, finalImagePath);
    try {
      // Was gated on customPrompt != null, so a preset-only completion (the normal case for both
      // the manual/operator path and a preset-based RELAX batch task) never got a gallery row at
      // all - and even when customPrompt was set, DesignState.initial() alone leaves
      // finalImagePath/presetSlug/style/... unset, so GalleryService.saveGeneration fell back to
      // imagePath="unknown". Found via live cloud testing 2026-10-04: an operator-completed free
      // manual task (DesignTask.status=COMPLETED, real finalImagePath) never appeared in
      // /design/history because of this. Fill the state from the now-completed task instead.
      int creditsSpent = task.getCreditsSpent() != null ? task.getCreditsSpent() : 0;
      DesignState state = DesignState.initial(taskId, task.getUserId(), task.getImagePath());
      state.setFinalImagePath(finalImagePath);
      state.setPresetSlug(task.getPresetSlug());
      state.setStyle(task.getStyle());
      state.setMood(task.getMood());
      state.setDescription(task.getDescription());
      state.setColorPalette(parseStringList(task.getColorPaletteJson()));
      state.setKeyElements(parseStringList(task.getKeyElementsJson()));
      galleryService.saveGeneration(state, creditsSpent);
    } catch (Exception e) {
      log.warn("Failed to save gallery entry for batch task: {}", taskId, e);
    }
    // notifyCompletion publishes to Redis, which the WebSocket listener immediately forwards to
    // the client - and the client reacts by re-fetching the task over a SEPARATE connection. Both
    // this method and its caller (ManualGenerationService#completeManualTask /
    // BatchCompletionService#processSingleResult) are @Transactional, so without this deferral the
    // push - and the client's resulting re-fetch - can land before THIS transaction (the one that
    // just wrote finalImagePath/products) commits: under READ_COMMITTED the re-fetch then sees the
    // pre-completion row - empty image, "Товары не подобраны". Found live 2026-10-04: Result screen
    // was blank on the very first render right after operator completion, fine on reopen a moment
    // later. The gallery save above stays synchronous (same connection/transaction, no race) - only
    // the push is deferred.
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          notifyCompletion(taskId, finalImagePath);
        }
      });
    } else {
      notifyCompletion(taskId, finalImagePath);
    }
  }

  private List<String> parseStringList(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      return objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {});
    } catch (Exception e) {
      log.warn("Failed to parse string-list JSON '{}': {}", json, e.getMessage());
      return List.of();
    }
  }

  public void notifyBatchFailed(String taskId, String error) {
    log.error("Batch generation failed for task: {}, error: {}", taskId, error);
    notifyFailure(taskId, error);
  }

  /**
   * Sends the "Дизайн готов" email - now a combined send that also shows the design image, any
   * matched/attached products with their summed cost, and a PDF download link. Covers every
   * completion path (AI, RELAX/batch, and the manual/0-CR operator path), since all of them
   * funnel through {@link #notifyCompletion}. Also used for resends (see
   * {@link #resendDesignCompletedEmail}), where {@code overrideEmail} lets the caller target an
   * address other than the account's own.
   *
   * @param respectNotificationPreference {@code true} for the automatic completion send (skipped
   *     if the account has turned email notifications off); {@code false} for an explicit resend
   *     ("Список на почту"), which always goes through regardless of that preference - that's the
   *     whole point of still offering it to accounts who opted out of the automatic one.
   */
  private void sendCombinedDesignEmail(
      String taskId, String overrideEmail, boolean respectNotificationPreference) {
    EmailService emailService = emailServiceProvider.getIfAvailable();
    if (emailService == null) {
      return;
    }
    try {
      DesignTask task = taskRepository.findByTaskId(taskId).orElse(null);
      if (task == null || task.getUserId() == null) {
        return;
      }
      User user = userRepository.findByUserId(task.getUserId()).orElse(null);
      if (respectNotificationPreference
          && user != null
          && Boolean.FALSE.equals(user.getEmailNotificationsEnabled())) {
        log.info("Skipping automatic design completed email - notifications disabled: taskId={}", taskId);
        return;
      }
      String recipient = overrideEmail;
      if (recipient == null || recipient.isBlank()) {
        recipient = user != null ? user.getEmail() : null;
      }
      if (recipient == null || recipient.isBlank()) {
        return;
      }

      String presetName = task.getPresetSlug() != null ? task.getPresetSlug() : "Кастомный";
      String resolution = task.getResolution() != null ? task.getResolution().getCode() : "2K";
      // Every task that actually went through the AI pipeline has a mode set - null here means this
      // was a manual (operator-fulfilled) generation, which never had a Fast/Relax mode to report.
      String mode = task.getMode() != null ? task.getMode().getCode() : "Индивидуальный";
      // The app's own navDeepLink (App.kt) handles interiorai://task/{id}/result, but mail apps will not open a
      // custom scheme - so with a website configured the email links to its /open/task/{id} page, which opens the app.
      String resultUrl = openLinkBaseUrl == null || openLinkBaseUrl.isBlank()
          ? "interiorai://task/" + taskId + "/result"
          : openLinkBaseUrl.replaceAll("/+$", "") + "/open/task/" + taskId;

      List<ProductListItem> products = parseProducts(task.getProductsJson());
      BigDecimal totalCost = products.stream()
          .map(ProductListItem::getPrice)
          .filter(Objects::nonNull)
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      if (totalCost.signum() <= 0) {
        totalCost = null;
      }

      DesignCompletedEmailData data = DesignCompletedEmailData.builder()
          .presetName(presetName)
          .resolution(resolution)
          .mode(mode)
          .resultUrl(resultUrl)
          .finalImagePath(task.getFinalImagePath())
          .products(products)
          .totalCost(totalCost)
          .build();

      String pdfPath = designPdfService.ensurePdf(taskId, data);
      if (pdfPath != null) {
        data = data.toBuilder().pdfPath(pdfPath).build();
      }

      emailService.sendDesignCompletedEmail(recipient, data);
      log.info("Design completed email sent: taskId={}, to={}", taskId, recipient);
    } catch (Exception e) {
      log.warn("Failed to send design completed email for task: {}", taskId, e);
    }
  }

  /** Resends the combined design-completed email - the "Список на почту" button's new job. */
  public void resendDesignCompletedEmail(String taskId, String toEmail) {
    sendCombinedDesignEmail(taskId, toEmail, false);
  }

  /**
   * Sends a "Новости и акции" marketing/promo email. Unlike {@link #sendCombinedDesignEmail},
   * there is no "explicit resend" exception here - marketing emails ALWAYS respect
   * {@code marketingEmailsEnabled}, since an opted-out account should never receive marketing
   * content regardless of who triggers the send.
   *
   * @return {@code true} if the email was actually sent, {@code false} if skipped (no such user,
   *     not opted in, no email transport configured, or no email address on file).
   */
  public boolean sendMarketingEmail(String userId, MarketingEmailData data) {
    EmailService emailService = emailServiceProvider.getIfAvailable();
    if (emailService == null) {
      return false;
    }
    User user = userRepository.findByUserId(userId).orElse(null);
    if (user == null || !Boolean.TRUE.equals(user.getMarketingEmailsEnabled())) {
      log.info("Skipping marketing email - not opted in or no such user: userId={}", userId);
      return false;
    }
    String recipient = user.getEmail();
    if (recipient == null || recipient.isBlank()) {
      return false;
    }
    emailService.sendMarketingEmail(recipient, data);
    log.info("Marketing email sent: userId={}, to={}, subject={}", userId, recipient, data.getSubject());
    return true;
  }

  /**
   * Mirrors {@code DesignResponse.parseSuggestedProducts} (designgen-api), but targets
   * {@link ProductListItem} and lives in designgen-application - designgen-api depends on
   * designgen-application, not the reverse, so that api-layer parser can't be reused directly.
   */
  @SuppressWarnings("unchecked")
  private List<ProductListItem> parseProducts(String productsJson) {
    if (productsJson == null || productsJson.isBlank()) {
      return List.of();
    }
    try {
      List<Object> raw = objectMapper.readValue(productsJson, List.class);
      List<ProductListItem> result = new ArrayList<>();
      for (Object item : raw) {
        if (item instanceof Map) {
          Map<String, Object> map = (Map<String, Object>) item;
          ProductListItem.ProductListItemBuilder builder = ProductListItem.builder()
              .name((String) map.get("name"))
              .purchaseUrl((String) map.get("purchaseUrl"))
              .imageUrl((String) map.get("imageUrl"));
          Object price = map.get("price");
          if (price instanceof Number) {
            builder.price(new BigDecimal(price.toString()));
          }
          result.add(builder.build());
        }
      }
      return result;
    } catch (Exception e) {
      log.warn("Failed to parse products JSON for email", e);
      return List.of();
    }
  }
}
