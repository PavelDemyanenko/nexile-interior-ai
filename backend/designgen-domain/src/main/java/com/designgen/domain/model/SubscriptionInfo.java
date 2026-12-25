package com.designgen.domain.model;

import java.time.LocalDateTime;

/**
 * Authoritative subscription state from provider's "subscription data (V4)" API. {@code expiry} is
 * the end of the currently paid period; {@code autoRenewing=false} means the subscription was
 * cancelled (by the user, the system or the developer) and will lapse at {@code expiry}.
 */
public record SubscriptionInfo(
        LocalDateTime expiry,
        boolean autoRenewing,
        Integer paymentState,
        Integer cancelReason) {

    public boolean isActiveAt(LocalDateTime now) {
        return expiry != null && expiry.isAfter(now);
    }
}
