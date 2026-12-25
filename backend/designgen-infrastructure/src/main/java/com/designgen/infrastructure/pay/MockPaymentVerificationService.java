package com.designgen.infrastructure.pay;

import java.time.LocalDateTime;

import com.designgen.domain.model.PurchaseInfo;
import com.designgen.domain.model.SubscriptionInfo;

import lombok.extern.slf4j.Slf4j;

/**
 * Dev/test fallback used when {@code billing.enabled} is not {@code true} (default). Lets
 * the whole purchase-confirmation flow (endpoint -> processor -> credit/subscription grant -> DB
 * row) be smoke-tested end to end without real provider credentials, mirroring
 * {@code LoggingPushService}'s role for push. It always reports the invoice as paid, so it must
 * never be wired in a real deployment.
 */
@Slf4j
public class MockPaymentVerificationService implements PaymentVerificationService {

    @Override
    public PurchaseInfo getPurchase(String invoiceId) {
        log.warn("Payment verification disabled - returning a synthetic CONFIRMED purchase for invoice {}."
                + " Product code and appUserId are read from the invoiceId itself"
                + " (format 'mock:<productCode>:<userId>[:<tag>]') to make local smoke tests useful.", invoiceId);
        String[] parts = invoiceId.split(":", 4);
        String productCode = parts.length > 1 ? parts[1] : "unknown";
        String appUserId = parts.length > 2 ? parts[2] : "unknown";
        // The optional tag makes invoices distinct (renewals); tag "refunded" reports a refund.
        String status = parts.length > 3 && "refunded".equals(parts[3]) ? "REFUNDED" : "CONFIRMED";
        return new PurchaseInfo(invoiceId, "mock-purchase-" + productCode + "-" + appUserId,
                "mock-order-" + invoiceId, productCode, appUserId, status, true);
    }

    /** purchaseId containing "expired" -> lapsed, "cancelled" -> won't renew, otherwise +30 days. */
    @Override
    public SubscriptionInfo getSubscription(String productCode, String purchaseId) {
        LocalDateTime now = LocalDateTime.now();
        if (purchaseId != null && purchaseId.contains("expired")) {
            return new SubscriptionInfo(now.minusDays(1), false, 1, 0);
        }
        boolean cancelled = purchaseId != null && purchaseId.contains("cancelled");
        return new SubscriptionInfo(now.plusDays(30), !cancelled, 1, cancelled ? 0 : null);
    }

    @Override
    public void cancelSubscription(String purchaseId) {
        log.warn("Payment verification disabled - pretending to cancel subscription {}", purchaseId);
    }
}
