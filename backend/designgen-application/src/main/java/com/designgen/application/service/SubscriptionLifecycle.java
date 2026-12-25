package com.designgen.application.service;

import java.time.LocalDateTime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.designgen.billing.model.Purchase;
import com.designgen.billing.model.Subscription;
import com.designgen.billing.service.PurchaseService;
import com.designgen.billing.service.SubscriptionService;
import com.designgen.domain.model.SubscriptionInfo;
import com.designgen.infrastructure.pay.PaymentVerificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Nightly reconciliation of paid subscriptions against provider (the source of truth for whether a
 * subscription is still paid): picks up renewals whose webhook was missed, records cancellations
 * ("won't renew, valid until DATE") and moves lapsed subscriptions to FREE, burning their unused
 * credits. Never grants credits by itself - credits only come from a verified provider payment.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionLifecycle {

    /** Grace after period end for a late renewal webhook before treating the subscription as lapsed. */
    static final int GRACE_DAYS = 2;

    private final SubscriptionService subscriptionService;
    private final PurchaseService purchaseService;
    private final PaymentVerificationService paymentVerificationService;

    @Scheduled(cron = "0 0 2 * * *")
    public void reconcileAll() {
        log.info("Running subscription reconciliation");
        for (Subscription sub : subscriptionService.findPaid()) {
            try {
                reconcile(sub);
            } catch (Exception e) {
                log.error("Failed to reconcile subscription for user {}", sub.getUserId(), e);
            }
        }
    }

    void reconcile(Subscription sub) {
        String userId = sub.getUserId();
        LocalDateTime now = LocalDateTime.now();
        boolean pastGrace = sub.getCurrentPeriodEnd() != null
                && sub.getCurrentPeriodEnd().isBefore(now.minusDays(GRACE_DAYS));

        Purchase purchase = purchaseService.findLatestSubscriptionPurchase(userId).orElse(null);
        if (purchase == null || purchase.getPurchaseId() == null) {
            // Manually/test-granted subscription with no provider payment behind it.
            if (pastGrace) {
                subscriptionService.endSubscription(userId, SubscriptionService.STATUS_EXPIRED,
                        "Subscription period ended (no provider payment)");
            }
            return;
        }

        retryCancelSuperseded(userId, purchase);

        SubscriptionInfo info;
        try {
            info = paymentVerificationService.getSubscription(purchase.getProductId(), purchase.getPurchaseId());
        } catch (Exception e) {
            log.warn("provider unavailable for user {} subscription, retrying next run: {}", userId, e.getMessage());
            return;
        }

        if (info.isActiveAt(now)) {
            subscriptionService.syncFromProvider(userId,
                    info.autoRenewing() ? SubscriptionService.STATUS_ACTIVE : SubscriptionService.STATUS_CANCELLED,
                    info.expiry());
        } else if (pastGrace || (info.expiry() != null && info.expiry().isBefore(now.minusDays(GRACE_DAYS)))) {
            subscriptionService.endSubscription(userId,
                    info.cancelReason() != null ? SubscriptionService.STATUS_CANCELLED : SubscriptionService.STATUS_EXPIRED,
                    "Subscription period ended");
        }
    }

    /** An earlier plan's subscription that is still auto-renewing after an upgrade would double-bill. */
    private void retryCancelSuperseded(String userId, Purchase current) {
        purchaseService.findSupersededSubscription(userId, current.getProductId()).ifPresent(old -> {
            try {
                SubscriptionInfo oldInfo =
                        paymentVerificationService.getSubscription(old.getProductId(), old.getPurchaseId());
                if (oldInfo.autoRenewing()) {
                    paymentVerificationService.cancelSubscription(old.getPurchaseId());
                    log.info("Cancelled still-renewing superseded subscription {} for user {}",
                            old.getPurchaseId(), userId);
                }
            } catch (Exception e) {
                log.warn("Could not check/cancel superseded subscription {}: {}", old.getPurchaseId(), e.getMessage());
            }
        });
    }
}
