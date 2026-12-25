package com.designgen.domain.model;

/**
 * Authoritative purchase data fetched directly from provider's server-to-server API by
 * {@code PaymentVerificationService} (designgen-infrastructure). Never constructed from
 * client-supplied or webhook-decrypted fields directly - those only carry an {@code invoiceId}
 * used to re-fetch this record from provider itself, so a compromised/lying client can't forge a
 * purchase.
 */
public record PurchaseInfo(
        String invoiceId,
        String purchaseId,
        String orderId,
        String productCode,
        String appUserId,
        String status,
        boolean sandbox) {

    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_PAID = "PAID";

    private static final String STATUS_REFUNDED = "REFUNDED";

    /** provider returned the money for this invoice (a completed refund). */
    public boolean isRefunded() {
        return STATUS_REFUNDED.equalsIgnoreCase(status);
    }

    public boolean isPaid() {
        return STATUS_CONFIRMED.equalsIgnoreCase(status) || STATUS_PAID.equalsIgnoreCase(status);
    }
}
