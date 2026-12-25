package com.designgen.infrastructure.mail;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Builds subject/text/html for each transactional email. Shared by every {@link EmailService}
 * implementation (Postbox/SES, local SMTP) so the templates and copy stay in one place regardless
 * of which transport actually delivers the message. A Spring bean (not manually {@code new}'d by
 * each {@link EmailService} impl like it used to be) so {@code DesignPdfService} can reuse the
 * exact same rendered HTML to produce the PDF version of the combined design-completed email.
 */
@Slf4j
@Component
public class EmailTemplateRenderer {

    @Value("${email.postbox.app-base-url:http://localhost:8080}")
    private String appBaseUrl;

    private final String welcomeTemplate;
    private final String passwordResetTemplate;
    private final String designCompletedTemplate;
    private final String orderConfirmedTemplate;
    private final String marketingPromoTemplate;

    public EmailTemplateRenderer() {
        this.welcomeTemplate = loadTemplate("templates/email/welcome.html");
        this.passwordResetTemplate = loadTemplate("templates/email/password-reset.html");
        this.designCompletedTemplate = loadTemplate("templates/email/design-completed.html");
        this.orderConfirmedTemplate = loadTemplate("templates/email/order-confirmed.html");
        this.marketingPromoTemplate = loadTemplate("templates/email/marketing-promo.html");
    }

    public record RenderedEmail(String subject, String text, String html) {}

    public RenderedEmail welcome(String name) {
        String html = welcomeTemplate
                .replace("{{username}}", safeName(name))
                .replace("{{app_base_url}}", appBaseUrl);
        String text = "Добро пожаловать, " + safeName(name)
                + "!\n\nВы успешно зарегистрировались в Interior AI."
                + "\nСоздавайте дизайны интерьеров с подбором мебели за секунды."
                + "\n\n— Команда Interior AI";
        return new RenderedEmail("Добро пожаловать в Interior AI", text, html);
    }

    public RenderedEmail passwordReset(String resetLink) {
        String html = passwordResetTemplate.replace("{{reset_link}}", resetLink);
        String text = "Восстановление пароля Interior AI\n\n"
                + "Мы получили запрос на сброс пароля для вашей учетной записи.\n"
                + "Перейдите по ссылке, чтобы задать новый пароль:\n" + resetLink + "\n\n"
                + "Ссылка действительна 30 минут. Если вы не запрашивали сброс — проигнорируйте это письмо.\n\n"
                + "— Команда Interior AI";
        return new RenderedEmail("Восстановление пароля — Interior AI", text, html);
    }

    /**
     * Combined "design completed" email - covers what used to be two separate sends (a bare
     * "design completed" notification, and a "product list" email only sent when there were
     * matched products). One send now always fires, with the products/cost/PDF sections simply
     * omitted when there's nothing to show.
     */
    public RenderedEmail designCompleted(DesignCompletedEmailData data) {
        return designCompleted(data, true);
    }

    /**
     * @param includeOpenProjectButton whether to render the "Открыть проект" deep-link button.
     *     {@code false} for the PDF render (see {@code DesignPdfService}) - the
     *     {@code interiorai://} deep link it points to isn't clickable/meaningful from a
     *     downloaded PDF, unlike in the email it's otherwise shared with.
     */
    public RenderedEmail designCompleted(DesignCompletedEmailData data, boolean includeOpenProjectButton) {
        String presetName = nullSafe(data.getPresetName(), "Кастомный");
        String resolution = nullSafe(data.getResolution(), "2K");
        String mode = nullSafe(data.getMode(), "Fast");
        List<ProductListItem> products = data.getProducts() != null ? data.getProducts() : List.of();

        String html = designCompletedTemplate
                .replace("{{preset_name}}", presetName)
                .replace("{{resolution}}", resolution)
                .replace("{{mode}}", mode)
                .replace("{{design_image_html}}", buildDesignImageHtml(data.getFinalImagePath()))
                .replace("{{total_cost_html}}", buildTotalCostHtml(data.getTotalCost()))
                .replace("{{products_section_html}}", buildProductsSectionHtml(products))
                .replace("{{pdf_button_html}}", buildPdfButtonHtml(data.getPdfPath()))
                .replace("{{open_project_button_html}}",
                        includeOpenProjectButton ? buildOpenProjectButtonHtml(data.getResultUrl()) : "");

        StringBuilder text = new StringBuilder();
        text.append("Ваш дизайн готов!\n\n")
                .append("Генерация успешно завершена.\n")
                .append("Стиль: ").append(presetName).append('\n')
                .append("Разрешение: ").append(resolution).append('\n')
                .append("Режим: ").append(mode).append("\n\n")
                .append("Открыть проект: ").append(data.getResultUrl()).append('\n');
        if (data.getTotalCost() != null && data.getTotalCost().signum() > 0) {
            text.append("\nОриентировочная стоимость мебели: ").append(approxPrice(data.getTotalCost())).append('\n');
        }
        if (!products.isEmpty()) {
            text.append("\nРекомендации из дизайна (").append(products.size())
                    .append("; изображения — ИИ-визуализация, точные данные на сайте продавца):\n");
            for (ProductListItem p : products) {
                text.append("— ").append(p.getName());
                if (p.getPrice() != null) {
                    text.append(" — ").append(approxPrice(p.getPrice()));
                }
                text.append('\n');
            }
        }
        if (data.getPdfPath() != null) {
            text.append("\nPDF-версия: ").append(fileUrl(data.getPdfPath())).append('\n');
        }
        text.append("\n— Команда Interior AI");

        return new RenderedEmail("Дизайн готов — Interior AI", text.toString(), html);
    }

    public RenderedEmail orderConfirmed(String orderId, String totalAmount, String itemsSummary) {
        String html = orderConfirmedTemplate
                .replace("{{order_id}}", orderId)
                .replace("{{total_amount}}", totalAmount)
                .replace("{{items_summary}}", itemsSummary)
                .replace("{{app_base_url}}", appBaseUrl);
        String text = "Заказ успешно оформлен!\n\n"
                + "Номер заказа: #" + orderId + "\n"
                + "Сумма: " + totalAmount + "\n"
                + "Состав:\n" + itemsSummary + "\n\n"
                + "— Команда Interior AI";
        return new RenderedEmail("Заказ оформлен — Interior AI", text, html);
    }

    /** "Новости и акции" marketing/promo email - see {@link MarketingEmailData}. */
    public RenderedEmail marketingPromo(MarketingEmailData data) {
        boolean hasBadge = data.getBadge() != null && !data.getBadge().isBlank();
        String html = marketingPromoTemplate
                .replace("{{subject}}", data.getSubject())
                .replace("{{headline}}", data.getHeadline())
                .replace("{{body_html}}", data.getBodyHtml())
                .replace("{{badge_html}}", hasBadge ? "<div class='badge'>" + data.getBadge() + "</div>" : "");

        String text = (hasBadge ? "[" + data.getBadge() + "]\n\n" : "")
                + data.getHeadline() + "\n\n"
                + stripHtml(data.getBodyHtml())
                + "\n\n— Команда Interior AI";

        return new RenderedEmail(data.getSubject(), text, html);
    }

    /** Short operator-facing notice; plain inline HTML (no template file - nobody but the operator reads it). */
    public RenderedEmail operatorTask(OperatorTaskEmailData data) {
        String kind = data.paid() ? "платная" : "бесплатная";
        String cost = data.paid() && data.creditsSpent() != null ? ", списано " + data.creditsSpent() + " CR" : "";
        boolean hasLink = data.adminUrl() != null && !data.adminUrl().isBlank();
        String details = "Ручная задача ждёт оператора (" + kind + cost + ").\n"
                + "Стиль: " + nullSafe(data.presetSlug(), "не указан") + "\n"
                + "Разрешение: " + nullSafe(data.resolution(), "—") + "\n"
                + "Задача: " + data.taskId();
        String html = "<div style='font-family:Arial,sans-serif;font-size:15px;line-height:1.5'>"
                + "<p><b>Ручная задача ждёт оператора</b> (" + escapeHtml(kind + cost) + ")</p>"
                + "<p>Стиль: " + escapeHtml(nullSafe(data.presetSlug(), "не указан")) + "<br>"
                + "Разрешение: " + escapeHtml(nullSafe(data.resolution(), "—")) + "<br>"
                + "Задача: " + escapeHtml(data.taskId()) + "</p>"
                + (hasLink ? "<p><a href='" + escapeHtml(data.adminUrl()) + "'>Открыть консоль оператора</a></p>" : "")
                + "</div>";
        String text = details + (hasLink ? "\n\nКонсоль оператора: " + data.adminUrl() : "");
        return new RenderedEmail("Новая ручная задача — Interior AI", text, html);
    }

    private String escapeHtml(String value) {
        return value == null ? "" : value
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String stripHtml(String html) {
        if (html == null) {
            return "";
        }
        // Insert paragraph breaks before stripping tags, so multiple <p> blocks don't run together.
        return html.replaceAll("(?i)</p>", "\n\n").replaceAll("<[^>]+>", "").trim();
    }

    private String buildDesignImageHtml(String finalImagePath) {
        if (finalImagePath == null || finalImagePath.isBlank()) {
            return "";
        }
        return "<img src='" + fileUrl(finalImagePath) + "' alt='Ваш дизайн' class='design-image' />";
    }

    private String buildTotalCostHtml(BigDecimal totalCost) {
        if (totalCost == null || totalCost.signum() <= 0) {
            return "";
        }
        return "<div class='info-box'>"
                + "<div class='info-label'>Ориентировочная стоимость мебели</div>"
                + "<p class='info-val'>" + approxPrice(totalCost) + "</p>"
                + "</div>";
    }

    /**
     * Catalog prices are reference values and may differ at the seller, so they are shown the same way as in the app
     * ({@code formatPrice} in ProductCard.kt): rounded DOWN (to 10 ₽ below 1000 ₽, else to 100 ₽) and prefixed "от".
     */
    static String approxPrice(BigDecimal price) {
        long value = price.longValue();
        long step = value < 1000 ? 10L : 100L;
        String digits = Long.toString((value / step) * step);
        StringBuilder sb = new StringBuilder("от ");
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(digits.charAt(i));
        }
        return sb.append(" ₽").toString();
    }

    private String buildOpenProjectButtonHtml(String resultUrl) {
        return "<a href='" + resultUrl + "' class='btn'>Открыть проект</a>";
    }

    private String buildPdfButtonHtml(String pdfPath) {
        if (pdfPath == null || pdfPath.isBlank()) {
            return "";
        }
        return "<a href='" + fileUrl(pdfPath) + "' class='btn-secondary'>Скачать PDF</a>";
    }

    private String buildProductsSectionHtml(List<ProductListItem> products) {
        if (products.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<h2 class='section-title'>Рекомендации из дизайна</h2>");
        sb.append("<p class='section-intro'>Мы подобрали мебель и декор под ваш стиль. ")
                .append("Изображения товаров — ИИ-визуализация по их характеристикам, реальные параметры могут отличаться; ")
                .append("точные данные — на сайте продавца.</p>");
        for (ProductListItem p : products) {
            sb.append("<div class='product-card'>");
            if (p.getImageUrl() != null && !p.getImageUrl().isBlank()) {
                sb.append("<img src='").append(resolveImageUrl(p.getImageUrl()))
                        .append("' alt='").append(p.getName())
                        .append("' class='product-image' />");
            }
            sb.append("<div class='product-title'>").append(p.getName()).append("</div>");
            if (p.getPrice() != null) {
                sb.append("<div class='product-price'>").append(approxPrice(p.getPrice())).append("</div>");
            }
            String url = p.getPurchaseUrl() != null ? p.getPurchaseUrl() : "#";
            sb.append("<a href='").append(url).append("' class='btn-link'>Купить в маркетплейсе</a>");
            sb.append("</div>");
        }
        return sb.toString();
    }

    private String fileUrl(String storageKey) {
        return appBaseUrl + "/api/v1/files/" + storageKey;
    }

    /**
     * A product's {@code imageUrl} is either a legacy absolute CDN link (tasks generated before
     * product images were mirrored into our own storage) or an internal storage key - only the
     * latter needs {@link #fileUrl(String)} wrapping.
     */
    private String resolveImageUrl(String imageUrl) {
        return (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) ? imageUrl : fileUrl(imageUrl);
    }

    private String safeName(String name) {
        return (name == null || name.isBlank()) ? "друг" : name;
    }

    private String nullSafe(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private String loadTemplate(String path) {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(path)) {
            if (is == null) {
                log.error("Email template not found: {}", path);
                throw new IllegalStateException("Email template not found: " + path);
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load email template: " + path, e);
        }
    }
}
