package com.designgen.infrastructure.pay;

import com.designgen.domain.model.PurchaseInfo;
import com.designgen.domain.model.SubscriptionInfo;

public interface PaymentVerificationService {

    /**
     * Fetches the authoritative state of a purchase/invoice directly from provider's server API.
     * This is the only source of truth used to decide whether to grant credits/a subscription -
     * client-reported and webhook-reported data are only ever used as a trigger to call this.
     */
    PurchaseInfo getPurchase(String invoiceId);

    /**
     * Current state of a subscription purchase (provider "subscription data V4"): paid-through date
     * and whether it will renew. {@code productCode} is the subscription id, {@code purchaseId}
     * the purchase token from the original invoice.
     */
    SubscriptionInfo getSubscription(String productCode, String purchaseId);

    /**
     * Cancels auto-renewal in provider; the subscription keeps working until the end of the
     * already-paid period but is never charged again.
     */
    void cancelSubscription(String purchaseId);
}
