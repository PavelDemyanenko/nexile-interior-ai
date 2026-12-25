package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.api.dto.request.SendMarketingEmailRequest;
import com.designgen.api.dto.response.SendMarketingEmailResponse;
import com.designgen.application.service.NotificationManager;
import com.designgen.infrastructure.mail.MarketingEmailData;

import lombok.RequiredArgsConstructor;

/**
 * Admin-only trigger for the "Новости и акции" marketing email - lets an operator send/preview
 * one to a specific account. There is deliberately no campaign/targeting/scheduling system here
 * (composing and bulk-sending real campaigns is a separate, unbuilt feature) - this exists so the
 * template and the opt-in gate (see {@link NotificationManager#sendMarketingEmail}) are exercised
 * by something real rather than sitting unused.
 */
@RestController
@RequestMapping("/api/v1/admin/marketing")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class MarketingAdminController {

    private final NotificationManager notificationManager;

    private static final String SAMPLE_BADGE = "СПЕЦПРЕДЛОЖЕНИЕ";
    private static final String SAMPLE_SUBJECT = "-20% на пакет кредитов «Оптимум» — только 3 дня";
    private static final String SAMPLE_HEADLINE = "Дарим скидку 20% на пакет «Оптимум»";
    private static final String SAMPLE_BODY_HTML =
            "<p>Специально для наших пользователей — скидка 20% на пакет «Оптимум» "
                    + "(150 CR), которого хватит на несколько проектов в высоком разрешении.</p>"
                    + "<p>Промокод <strong>WELCOME20</strong> действует 3 дня с момента получения письма.</p>"
                    + "<p>Откройте приложение Interior AI и примените промокод на экране "
                    + "«Тарифы и кредиты», чтобы воспользоваться предложением.</p>";

    @PostMapping("/send-sample")
    public ResponseEntity<SendMarketingEmailResponse> sendSample(
            @Valid @RequestBody SendMarketingEmailRequest request) {
        MarketingEmailData data = MarketingEmailData.builder()
                .badge(orDefault(request.getBadge(), SAMPLE_BADGE))
                .subject(orDefault(request.getSubject(), SAMPLE_SUBJECT))
                .headline(orDefault(request.getHeadline(), SAMPLE_HEADLINE))
                .bodyHtml(orDefault(request.getBodyHtml(), SAMPLE_BODY_HTML))
                .build();

        boolean sent = notificationManager.sendMarketingEmail(request.getUserId(), data);
        String reason = sent ? null : "Аккаунт не подписан на новости и акции, не найден, или email не настроен";
        return ResponseEntity.ok(SendMarketingEmailResponse.builder().sent(sent).reason(reason).build());
    }

    private String orDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
