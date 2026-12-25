package com.designgen.application.service;

import org.springframework.stereotype.Service;

import com.designgen.billing.model.StoreProduct;
import com.designgen.billing.service.PurchaseService;
import com.designgen.domain.model.PurchaseInfo;
import com.designgen.domain.model.SubscriptionInfo;
import com.designgen.infrastructure.pay.PaymentVerificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Bridges infrastructure (provider server API calls) and billing (credit/subscription grants) -
 * these two modules don't depend on each other, so this application-layer facade is where they
 * meet, mirroring {@link CreditManager}'s role for the generation pipeline. Called from both the
 * client-triggered confirm endpoint and the server notification webhook (designgen-api).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseProcessor {

    private final PaymentVerificationService paymentVerificationService;
    private final PurchaseService purchaseService;

    /**
     * @param expectedUserId the JWT-authenticated caller's user id when triggered by the client's
     *                       own confirm request, or {@code null} when triggered by the webhook
     *                       (which has no caller identity to cross-check against).
     */
    public void processInvoice(String invoiceId, String expectedUserId) {
        PurchaseInfo info = paymentVerificationService.getPurchase(invoiceId);

        StoreProduct product = resolveProduct(info);
        SubscriptionInfo subscription = null;
        if (product != null && product.getType() == StoreProduct.StoreProductType.SUBSCRIPTION
                && info.isPaid() && info.purchaseId() != null) {
            try {
                subscription = paymentVerificationService.getSubscription(product.getProductId(), info.purchaseId());
            } catch (Exception e) {
                // Falls back to now + period length; the nightly reconciliation corrects it later.
                log.warn("Could not fetch provider subscription data for purchase {}: {}", info.purchaseId(), e.getMessage());
            }
        }

        PurchaseService.Outcome outcome =
                purchaseService.applyVerifiedPurchase(info, expectedUserId, subscription);

        if (outcome == PurchaseService.Outcome.APPLIED && product != null
                && product.getType() == StoreProduct.StoreProductType.SUBSCRIPTION) {
            cancelSupersededSubscription(info.appUserId(), product);
        }
    }

    /** After a switch to another plan, stop the old provider subscription so it is not billed again. */
    private void cancelSupersededSubscription(String userId, StoreProduct newProduct) {
        purchaseService.findSupersededSubscription(userId, newProduct.getProductId()).ifPresent(old -> {
            try {
                paymentVerificationService.cancelSubscription(old.getPurchaseId());
                log.info("Cancelled superseded provider subscription {} for user {}", old.getPurchaseId(), userId);
            } catch (Exception e) {
                // Retried by the nightly SubscriptionLifecycle (old sub still auto-renewing).
                log.warn("Failed to cancel superseded subscription {} for user {}: {}",
                        old.getPurchaseId(), userId, e.getMessage());
            }
        });
    }

    private StoreProduct resolveProduct(PurchaseInfo info) {
        try {
            return StoreProduct.resolve(info.productCode());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
