package com.designgen.billing.service;

import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.designgen.billing.model.Plan;
import com.designgen.billing.model.StoreProduct;
import com.designgen.billing.model.TransactionType;
import com.designgen.billing.model.Purchase;
import com.designgen.billing.repository.PurchaseRepository;
import com.designgen.domain.model.PurchaseInfo;
import com.designgen.domain.model.SubscriptionInfo;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Applies an already-verified provider purchase ({@link PurchaseInfo}, fetched by
 * {@code PaymentVerificationService} directly from provider's API) to the user's credits or
 * subscription, exactly once per {@code invoiceId}. Called from both the client-triggered confirm
 * endpoint and the server notification webhook - see
 * {@code com.designgen.application.service.PurchaseProcessor} for the bridge that fetches
 * {@link PurchaseInfo} from infrastructure and hands it here.
 *
 * <p>Deliberately NOT {@code @Transactional} at the top level: the reservation insert below must
 * commit (or fail on the unique constraint) in its own transaction *before* granting anything, so
 * that a concurrent call for the same {@code invoiceId} (client confirm racing the webhook) reliably
 * loses the race via the DB constraint instead of both granting credits. Wrapping this method in a
 * single transaction would keep the insert's constraint violation uncommitted and abort the whole
 * transaction instead of being catchable here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_REFUNDED = "REFUNDED";

    private final PurchaseRepository purchaseRepository;
    private final CreditService creditService;
    private final SubscriptionService subscriptionService;

    public enum Outcome {
        /** Credits/subscription granted by this call. */
        APPLIED,
        /** Nothing to do (already processed, unpaid, or lost a race). */
        SKIPPED,
        /** A previously confirmed purchase was refunded and its effect rolled back. */
        REFUNDED
    }

    /** Convenience overload without provider subscription data (period falls back to the default). */
    public Outcome applyVerifiedPurchase(PurchaseInfo info, String expectedUserId) {
        return applyVerifiedPurchase(info, expectedUserId, null);
    }

    /**
     * @param subscription provider's V4 subscription data for a subscription invoice (paid-through
     *                     date, auto-renew flag); {@code null} if unavailable or not a subscription.
     */
    public Outcome applyVerifiedPurchase(
            PurchaseInfo info, String expectedUserId, SubscriptionInfo subscription) {
        java.util.Optional<Purchase> existing = purchaseRepository.findByInvoiceId(info.invoiceId());
        if (existing.isPresent()) {
            if (info.isRefunded() && STATUS_CONFIRMED.equals(existing.get().getStatus())) {
                revoke(existing.get());
                return Outcome.REFUNDED;
            }
            // Any existing row - PENDING (another call is/was processing it) or CONFIRMED (already
            // done) - means we must not grant again. A row stuck in PENDING forever (a crash
            // between reserve() and markConfirmed()) is a rare edge case left for manual ops
            // reconciliation via this same audit table, not retried automatically.
            log.info("provider invoice {} already reserved/processed, skipping", info.invoiceId());
            return Outcome.SKIPPED;
        }
        if (!info.isPaid()) {
            log.info("provider invoice {} not yet paid (status={}), skipping", info.invoiceId(), info.status());
            return Outcome.SKIPPED;
        }
        if (info.appUserId() == null || info.appUserId().isBlank()) {
            // The app must pass appUserId to provider when starting the purchase; without it the
            // invoice can't be tied to an account (crediting "null", or letting any user claim
            // someone else's invoice by id, are both wrong).
            log.error("provider invoice {} has no appUserId - cannot attribute it to an account", info.invoiceId());
            if (expectedUserId != null) {
                throw new BusinessException(
                        "provider invoice " + info.invoiceId() + " is not bound to an account",
                        ErrorCodes.AUTHORIZATION_FAILED);
            }
            return Outcome.SKIPPED;
        }
        if (expectedUserId != null && !expectedUserId.equals(info.appUserId())) {
            throw new BusinessException(
                    "provider invoice " + info.invoiceId() + " belongs to a different user",
                    ErrorCodes.AUTHORIZATION_FAILED);
        }

        StoreProduct product;
        try {
            product = StoreProduct.resolve(info.productCode());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage(), ErrorCodes.INVALID_INPUT);
        }

        if (!reserve(info, product)) {
            log.info("Lost the race to process provider invoice {}, another call is handling it", info.invoiceId());
            return Outcome.SKIPPED;
        }

        Integer creditsGranted = null;
        switch (product.getType()) {
            case CREDIT_PACK -> {
                creditService.purchase(info.appUserId(), product.getCredits(),
                        "provider purchase " + info.invoiceId());
                creditsGranted = product.getCredits();
            }
            case SUBSCRIPTION -> applySubscription(info.appUserId(), product.getPlan(), subscription);
        }

        markConfirmed(info.invoiceId(), creditsGranted);
        log.info("Applied provider purchase: invoice={}, user={}, product={}",
                info.invoiceId(), info.appUserId(), product.getProductId());
        return Outcome.APPLIED;
    }

    /**
     * The subscription this user paid for before switching to {@code newProductId} (which provider
     * keeps renewing on its own until cancelled), if any - the caller cancels it so the user is
     * not billed twice after an upgrade.
     */
    public java.util.Optional<Purchase> findSupersededSubscription(String userId, String newProductId) {
        return purchaseRepository
                .findFirstByUserIdAndProductTypeAndStatusAndProductIdNotOrderByIdDesc(
                        userId, StoreProduct.StoreProductType.SUBSCRIPTION, STATUS_CONFIRMED, newProductId)
                .filter(p -> p.getPurchaseId() != null);
    }

    /** The user's latest confirmed purchase of a subscription product (its purchaseId is the provider token). */
    public java.util.Optional<Purchase> findLatestSubscriptionPurchase(String userId) {
        return purchaseRepository.findFirstByUserIdAndProductTypeAndStatusOrderByIdDesc(
                userId, StoreProduct.StoreProductType.SUBSCRIPTION, STATUS_CONFIRMED);
    }

    private void applySubscription(String userId, Plan plan, SubscriptionInfo subscription) {
        LocalDateTime periodEnd = subscription != null ? subscription.expiry() : null;
        Plan current = subscriptionService.getOrCreateSubscription(userId).getPlan();
        if (current == plan) {
            subscriptionService.renew(userId, plan, periodEnd);
        } else {
            subscriptionService.upgrade(userId, plan, periodEnd);
        }
        if (subscription != null && !subscription.autoRenewing()) {
            subscriptionService.syncFromProvider(userId, SubscriptionService.STATUS_CANCELLED, periodEnd);
        }
    }

    /** Rolls back a confirmed purchase provider has refunded. Idempotent via the row status. */
    private void revoke(Purchase purchase) {
        purchase.setStatus(STATUS_REFUNDED);
        purchase.setProcessedAt(LocalDateTime.now());
        purchaseRepository.save(purchase);
        String userId = purchase.getUserId();
        if (purchase.getProductType() == StoreProduct.StoreProductType.CREDIT_PACK) {
            int credits = purchase.getCreditsGranted() != null ? purchase.getCreditsGranted() : 0;
            creditService.burn(userId, credits, TransactionType.CLAWBACK,
                    "provider refund " + purchase.getInvoiceId());
        } else if (subscriptionService.getOrCreateSubscription(userId).getPlan() == purchase.getPlan()) {
            // Only end it if the user is still on the refunded plan (not already upgraded past it).
            subscriptionService.endSubscription(userId, SubscriptionService.STATUS_EXPIRED,
                    "provider refund " + purchase.getInvoiceId());
        }
        log.info("Rolled back refunded provider purchase: invoice={}, user={}, product={}",
                purchase.getInvoiceId(), userId, purchase.getProductId());
    }

    /** Inserts the PENDING marker row. Returns false if a concurrent call already inserted one. */
    private boolean reserve(PurchaseInfo info, StoreProduct product) {
        Purchase purchase = Purchase.builder()
                .invoiceId(info.invoiceId())
                .purchaseId(info.purchaseId())
                .orderId(info.orderId())
                .userId(info.appUserId())
                .productId(product.getProductId())
                .productType(product.getType())
                .plan(product.getPlan())
                .status(STATUS_PENDING)
                .sandbox(info.sandbox())
                .build();
        try {
            purchaseRepository.saveAndFlush(purchase);
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }

    private void markConfirmed(String invoiceId, Integer creditsGranted) {
        purchaseRepository.findByInvoiceId(invoiceId).ifPresent(purchase -> {
            purchase.setCreditsGranted(creditsGranted);
            purchase.setStatus(STATUS_CONFIRMED);
            purchase.setProcessedAt(LocalDateTime.now());
            purchaseRepository.save(purchase);
        });
    }
}
