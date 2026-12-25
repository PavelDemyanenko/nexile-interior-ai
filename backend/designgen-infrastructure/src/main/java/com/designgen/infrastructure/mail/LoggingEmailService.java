package com.designgen.infrastructure.mail;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class LoggingEmailService implements EmailService {

    @Override
    public void sendWelcomeEmail(String to, String name) {
        log.info("[EMAIL][DEV] Welcome email would be sent to={}, name={}", to, name);
    }

    @Override
    public void sendPasswordResetEmail(String to, String resetLink) {
        log.info("[EMAIL][DEV] Password reset email would be sent to={}, resetLink={}", to, resetLink);
    }

    @Override
    public void sendDesignCompletedEmail(String to, DesignCompletedEmailData data) {
        log.info("[EMAIL][DEV] Design completed email would be sent to={}, preset={}, resolution={}, mode={}, "
                        + "url={}, image={}, productCount={}, totalCost={}, pdf={}",
                to, data.getPresetName(), data.getResolution(), data.getMode(), data.getResultUrl(),
                data.getFinalImagePath(), data.getProducts() != null ? data.getProducts().size() : 0,
                data.getTotalCost(), data.getPdfPath());
    }

    @Override
    public void sendOrderConfirmedEmail(String to, String orderId, String totalAmount, String itemsSummary) {
        log.info("[EMAIL][DEV] Order confirmed email would be sent to={}, orderId={}, total={}, items={}",
                to, orderId, totalAmount, itemsSummary);
    }

    @Override
    public void sendMarketingEmail(String to, MarketingEmailData data) {
        log.info("[EMAIL][DEV] Marketing email would be sent to={}, subject={}", to, data.getSubject());
    }

    @Override
    public void sendOperatorTaskEmail(String to, OperatorTaskEmailData data) {
        log.info("[EMAIL][DEV] Operator task email would be sent to={}, taskId={}, paid={}, preset={}, resolution={}",
                to, data.taskId(), data.paid(), data.presetSlug(), data.resolution());
    }
}
