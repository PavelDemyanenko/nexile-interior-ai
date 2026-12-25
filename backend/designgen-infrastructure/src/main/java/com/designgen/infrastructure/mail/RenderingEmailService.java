package com.designgen.infrastructure.mail;

import java.util.Objects;

/**
 * Shared part of the real email transports ({@link PostboxEmailService}, {@link SmtpEmailService}):
 * every message kind is rendered from the same {@link EmailTemplateRenderer} templates, only the way a
 * rendered message is delivered differs.
 */
abstract class RenderingEmailService implements EmailService {

    private final EmailTemplateRenderer renderer;

    RenderingEmailService(EmailTemplateRenderer renderer) {
        this.renderer = Objects.requireNonNull(renderer, "renderer");
    }

    /** Delivers an already rendered message; throws if the transport fails. */
    protected abstract void send(String to, EmailTemplateRenderer.RenderedEmail email);

    @Override
    public void sendWelcomeEmail(String to, String name) {
        send(to, renderer.welcome(name));
    }

    @Override
    public void sendPasswordResetEmail(String to, String resetLink) {
        send(to, renderer.passwordReset(resetLink));
    }

    @Override
    public void sendDesignCompletedEmail(String to, DesignCompletedEmailData data) {
        send(to, renderer.designCompleted(data));
    }

    @Override
    public void sendOrderConfirmedEmail(String to, String orderId, String totalAmount, String itemsSummary) {
        send(to, renderer.orderConfirmed(orderId, totalAmount, itemsSummary));
    }

    @Override
    public void sendMarketingEmail(String to, MarketingEmailData data) {
        send(to, renderer.marketingPromo(data));
    }

    @Override
    public void sendOperatorTaskEmail(String to, OperatorTaskEmailData data) {
        send(to, renderer.operatorTask(data));
    }
}
