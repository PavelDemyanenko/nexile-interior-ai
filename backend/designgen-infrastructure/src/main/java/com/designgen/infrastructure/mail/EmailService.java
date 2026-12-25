package com.designgen.infrastructure.mail;

public interface EmailService {

    void sendWelcomeEmail(String to, String name);

    void sendPasswordResetEmail(String to, String resetLink);

    void sendDesignCompletedEmail(String to, DesignCompletedEmailData data);

    void sendOrderConfirmedEmail(String to, String orderId, String totalAmount, String itemsSummary);

    void sendMarketingEmail(String to, MarketingEmailData data);

    /** Tells the operator that a manual generation is waiting for them (see {@link OperatorTaskEmailData}). */
    void sendOperatorTaskEmail(String to, OperatorTaskEmailData data);
}
