package com.designgen.application.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.billing.model.Plan;
import com.designgen.billing.model.Purchase;
import com.designgen.billing.model.Subscription;
import com.designgen.billing.service.PurchaseService;
import com.designgen.billing.service.SubscriptionService;
import com.designgen.domain.model.SubscriptionInfo;
import com.designgen.infrastructure.pay.PaymentVerificationService;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionLifecycle unit tests")
class SubscriptionLifecycleTest {

    @Mock
    private SubscriptionService subscriptionService;
    @Mock
    private PurchaseService purchaseService;
    @Mock
    private PaymentVerificationService verification;

    @InjectMocks
    private SubscriptionLifecycle lifecycle;

    private static final String USER = "user-1";

    private Subscription sub(int periodEndOffsetDays) {
        return Subscription.builder().userId(USER).plan(Plan.PROFI).status("ACTIVE").creditsPerMonth(300)
                .creditsUsedThisMonth(0).currentPeriodEnd(LocalDateTime.now().plusDays(periodEndOffsetDays)).build();
    }

    private void purchaseOnRecord() {
        Purchase p = Purchase.builder().userId(USER).productId("plan_profi").purchaseId("pid").build();
        when(purchaseService.findLatestSubscriptionPurchase(USER)).thenReturn(Optional.of(p));
        when(purchaseService.findSupersededSubscription(USER, "plan_profi")).thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("still-paid subscription that won't renew becomes CANCELLED with provider's expiry")
    void cancelledButStillPaid() {
        purchaseOnRecord();
        LocalDateTime expiry = LocalDateTime.now().plusDays(10);
        when(verification.getSubscription("plan_profi", "pid"))
                .thenReturn(new SubscriptionInfo(expiry, false, 1, 0));

        lifecycle.reconcile(sub(10));

        verify(subscriptionService).syncFromProvider(USER, SubscriptionService.STATUS_CANCELLED, expiry);
        verify(subscriptionService, never()).endSubscription(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("missed renewal webhook: provider says paid into the future, period end is extended")
    void missedRenewalIsPickedUp() {
        purchaseOnRecord();
        LocalDateTime expiry = LocalDateTime.now().plusDays(29);
        when(verification.getSubscription("plan_profi", "pid"))
                .thenReturn(new SubscriptionInfo(expiry, true, 1, null));

        lifecycle.reconcile(sub(-5));

        verify(subscriptionService).syncFromProvider(USER, SubscriptionService.STATUS_ACTIVE, expiry);
    }

    @Test
    @DisplayName("lapsed past the grace period: moved to FREE")
    void lapsedSubscriptionEnds() {
        purchaseOnRecord();
        when(verification.getSubscription("plan_profi", "pid"))
                .thenReturn(new SubscriptionInfo(LocalDateTime.now().minusDays(5), false, 1, 1));

        lifecycle.reconcile(sub(-5));

        verify(subscriptionService).endSubscription(eq(USER), eq(SubscriptionService.STATUS_CANCELLED), anyString());
    }

    @Test
    @DisplayName("expired inside the grace period: left alone (renewal webhook may still arrive)")
    void gracePeriodRespected() {
        purchaseOnRecord();
        when(verification.getSubscription("plan_profi", "pid"))
                .thenReturn(new SubscriptionInfo(LocalDateTime.now().minusHours(3), true, 1, null));

        lifecycle.reconcile(sub(0));

        verify(subscriptionService, never()).endSubscription(anyString(), anyString(), anyString());
        verify(subscriptionService, never()).syncFromProvider(anyString(), anyString(), any());
    }

    @Test
    @DisplayName("provider unavailable: nothing changes, retried next night")
    void providerDownIsNoOp() {
        purchaseOnRecord();
        when(verification.getSubscription("plan_profi", "pid")).thenThrow(new IllegalStateException("down"));

        lifecycle.reconcile(sub(-10));

        verify(subscriptionService, never()).endSubscription(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("subscription with no provider payment behind it lapses after the grace period")
    void unpaidGrantLapses() {
        when(purchaseService.findLatestSubscriptionPurchase(USER)).thenReturn(Optional.empty());

        lifecycle.reconcile(sub(-5));

        verify(subscriptionService).endSubscription(eq(USER), eq(SubscriptionService.STATUS_EXPIRED), anyString());
    }
}
