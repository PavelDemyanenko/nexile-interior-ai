package com.designgen.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.designgen.billing.model.Plan;
import com.designgen.billing.model.Purchase;
import com.designgen.billing.repository.PurchaseRepository;
import com.designgen.domain.model.PurchaseInfo;
import com.designgen.shared.exception.BusinessException;

/**
 * {@link PurchaseRepository} is faked with a single-row in-memory reference (rather than
 * plain Mockito stubbing) because the idempotency/race-guard behavior under test depends on
 * {@code findByInvoiceId} seeing what a prior {@code saveAndFlush}/{@code save} call in the *same*
 * test actually persisted - a fixed {@code when(...).thenReturn(...)} can't express that.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PurchaseService unit tests")
class PurchaseServiceTest {

    @Mock
    private PurchaseRepository purchaseRepository;
    @Mock
    private CreditService creditService;
    @Mock
    private SubscriptionService subscriptionService;

    @InjectMocks
    private PurchaseService service;

    private static final String USER_ID = "user-1";
    private final AtomicReference<Purchase> stored = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        stored.set(null);
        lenient().when(purchaseRepository.findByInvoiceId(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));
        lenient().when(purchaseRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Purchase p = inv.getArgument(0);
            stored.set(p);
            return p;
        });
        lenient().when(purchaseRepository.save(any())).thenAnswer(inv -> {
            Purchase p = inv.getArgument(0);
            stored.set(p);
            return p;
        });
    }

    private PurchaseInfo paidCreditPack(String invoiceId) {
        return new PurchaseInfo(invoiceId, "purchase-1", "order-1", "credits_150", USER_ID, "CONFIRMED", true);
    }

    @Nested
    @DisplayName("credit pack purchases")
    class CreditPack {

        @Test
        @DisplayName("grants credits and records the invoice once")
        void grantsCredits() {
            service.applyVerifiedPurchase(paidCreditPack("inv-1"), USER_ID);

            verify(creditService).purchase(eq(USER_ID), eq(150), anyString());
            verify(subscriptionService, never()).upgrade(anyString(), any(), any());
            assertThat(stored.get().getStatus()).isEqualTo("CONFIRMED");
            assertThat(stored.get().getCreditsGranted()).isEqualTo(150);
        }

        @Test
        @DisplayName("already-confirmed invoice is a no-op")
        void idempotent() {
            stored.set(Purchase.builder().invoiceId("inv-1").status("CONFIRMED").build());

            service.applyVerifiedPurchase(paidCreditPack("inv-1"), USER_ID);

            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("not-yet-paid invoice is not granted")
        void notYetPaid() {
            PurchaseInfo pending =
                    new PurchaseInfo("inv-1", "p", "o", "credits_150", USER_ID, "INVOICE_CREATED", true);

            service.applyVerifiedPurchase(pending, USER_ID);

            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("mismatched appUserId is rejected")
        void userMismatch() {
            assertThatThrownBy(() -> service.applyVerifiedPurchase(paidCreditPack("inv-1"), "someone-else"))
                    .isInstanceOf(BusinessException.class);
            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("unknown productId is rejected")
        void unknownProduct() {
            PurchaseInfo unknown =
                    new PurchaseInfo("inv-1", "p", "o", "not_a_real_product", USER_ID, "CONFIRMED", true);

            assertThatThrownBy(() -> service.applyVerifiedPurchase(unknown, USER_ID))
                    .isInstanceOf(BusinessException.class);
            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("losing the reservation race grants nothing")
        void lostRace() {
            lenient().when(purchaseRepository.saveAndFlush(any()))
                    .thenThrow(new DataIntegrityViolationException("duplicate invoice_id"));

            service.applyVerifiedPurchase(paidCreditPack("inv-1"), USER_ID);

            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("webhook path (no expectedUserId) trusts provider's reported appUserId")
        void webhookPathNoExpectedUser() {
            service.applyVerifiedPurchase(paidCreditPack("inv-1"), null);

            verify(creditService).purchase(eq(USER_ID), eq(150), anyString());
        }
    }

    @Nested
    @DisplayName("invoices without an appUserId")
    class MissingAppUserId {

        private final PurchaseInfo unbound =
                new PurchaseInfo("inv-9", "p", "o", "credits_150", null, "CONFIRMED", false);

        @Test
        @DisplayName("client confirm is rejected instead of guessing the owner")
        void clientRejected() {
            assertThatThrownBy(() -> service.applyVerifiedPurchase(unbound, USER_ID))
                    .isInstanceOf(BusinessException.class);
            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("webhook is skipped, never crediting a null user")
        void webhookSkipped() {
            assertThat(service.applyVerifiedPurchase(unbound, null))
                    .isEqualTo(PurchaseService.Outcome.SKIPPED);
            verify(creditService, never()).purchase(any(), anyInt(), anyString());
        }
    }

    private com.designgen.billing.model.Subscription currentPlan(Plan plan) {
        com.designgen.billing.model.Subscription sub = com.designgen.billing.model.Subscription.builder()
                .userId(USER_ID).plan(plan).status("ACTIVE").creditsPerMonth(plan.getCreditsPerMonth())
                .creditsUsedThisMonth(0).build();
        lenient().when(subscriptionService.getOrCreateSubscription(USER_ID)).thenReturn(sub);
        return sub;
    }

    private static final java.time.LocalDateTime EXPIRY = java.time.LocalDateTime.now().plusDays(30);

    @Nested
    @DisplayName("subscription purchases")
    class SubscriptionPurchases {

        @Test
        @DisplayName("first paid plan (from FREE) upgrades and uses provider's period end")
        void upgradesFromFree() {
            currentPlan(Plan.FREE);
            PurchaseInfo info =
                    new PurchaseInfo("inv-2", "p", "o", "plan_profi", USER_ID, "PAID", false);

            PurchaseService.Outcome outcome = service.applyVerifiedPurchase(info, USER_ID,
                    new com.designgen.domain.model.SubscriptionInfo(EXPIRY, true, 1, null));

            assertThat(outcome).isEqualTo(PurchaseService.Outcome.APPLIED);
            verify(subscriptionService).upgrade(USER_ID, Plan.PROFI, EXPIRY);
            verify(subscriptionService, never()).renew(anyString(), any(), any());
            verify(creditService, never()).purchase(anyString(), anyInt(), anyString());
        }

        @Test
        @DisplayName("a new invoice for the same plan is a renewal, not an INVALID_INPUT upgrade")
        void renewsSamePlan() {
            currentPlan(Plan.PROFI);
            PurchaseInfo info =
                    new PurchaseInfo("inv-3", "p", "o", "plan_profi", USER_ID, "CONFIRMED", false);

            service.applyVerifiedPurchase(info, USER_ID,
                    new com.designgen.domain.model.SubscriptionInfo(EXPIRY, true, 1, null));

            verify(subscriptionService).renew(USER_ID, Plan.PROFI, EXPIRY);
            verify(subscriptionService, never()).upgrade(anyString(), any(), any());
            assertThat(stored.get().getStatus()).isEqualTo("CONFIRMED");
        }

        @Test
        @DisplayName("subscription cancelled in provider is marked CANCELLED but keeps its period")
        void cancelledAutoRenew() {
            currentPlan(Plan.FREE);
            PurchaseInfo info =
                    new PurchaseInfo("inv-4", "p", "o", "plan_start", USER_ID, "CONFIRMED", false);

            service.applyVerifiedPurchase(info, USER_ID,
                    new com.designgen.domain.model.SubscriptionInfo(EXPIRY, false, 1, 0));

            verify(subscriptionService).syncFromProvider(USER_ID, SubscriptionService.STATUS_CANCELLED, EXPIRY);
        }
    }

    @Nested
    @DisplayName("refunds")
    class Refunds {

        @Test
        @DisplayName("refunded credit pack claws the credits back, once")
        void refundedPack() {
            stored.set(Purchase.builder().invoiceId("inv-1").userId(USER_ID).productId("credits_150")
                    .productType(com.designgen.billing.model.StoreProduct.StoreProductType.CREDIT_PACK)
                    .creditsGranted(150).status("CONFIRMED").build());
            PurchaseInfo refunded =
                    new PurchaseInfo("inv-1", "p", "o", "credits_150", USER_ID, "REFUNDED", true);

            assertThat(service.applyVerifiedPurchase(refunded, USER_ID))
                    .isEqualTo(PurchaseService.Outcome.REFUNDED);
            verify(creditService).burn(eq(USER_ID), eq(150),
                    eq(com.designgen.billing.model.TransactionType.CLAWBACK), anyString());
            assertThat(stored.get().getStatus()).isEqualTo("REFUNDED");

            // Second delivery of the same refund notification does nothing.
            assertThat(service.applyVerifiedPurchase(refunded, USER_ID))
                    .isEqualTo(PurchaseService.Outcome.SKIPPED);
            verify(creditService, org.mockito.Mockito.times(1)).burn(anyString(), anyInt(), any(), anyString());
        }

        @Test
        @DisplayName("refunded subscription ends the plan when the user is still on it")
        void refundedSubscription() {
            currentPlan(Plan.PROFI);
            stored.set(Purchase.builder().invoiceId("inv-2").userId(USER_ID).productId("plan_profi")
                    .productType(com.designgen.billing.model.StoreProduct.StoreProductType.SUBSCRIPTION)
                    .plan(Plan.PROFI).status("CONFIRMED").build());
            PurchaseInfo refunded =
                    new PurchaseInfo("inv-2", "p", "o", "plan_profi", USER_ID, "REFUNDED", false);

            service.applyVerifiedPurchase(refunded, USER_ID);

            verify(subscriptionService).endSubscription(eq(USER_ID), eq(SubscriptionService.STATUS_EXPIRED), anyString());
        }

        @Test
        @DisplayName("refund of an old subscription after an upgrade leaves the current plan alone")
        void refundedOldSubscriptionAfterUpgrade() {
            currentPlan(Plan.STUDIO);
            stored.set(Purchase.builder().invoiceId("inv-2").userId(USER_ID).productId("plan_profi")
                    .productType(com.designgen.billing.model.StoreProduct.StoreProductType.SUBSCRIPTION)
                    .plan(Plan.PROFI).status("CONFIRMED").build());
            PurchaseInfo refunded =
                    new PurchaseInfo("inv-2", "p", "o", "plan_profi", USER_ID, "REFUNDED", false);

            service.applyVerifiedPurchase(refunded, USER_ID);

            verify(subscriptionService, never()).endSubscription(anyString(), anyString(), anyString());
        }
    }
}
