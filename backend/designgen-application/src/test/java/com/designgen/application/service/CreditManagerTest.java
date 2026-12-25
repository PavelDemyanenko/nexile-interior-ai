package com.designgen.application.service;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.billing.service.CreditService;
import com.designgen.billing.service.SubscriptionService;

@ExtendWith(MockitoExtension.class)
@DisplayName("CreditManager unit tests (refund contract)")
class CreditManagerTest {

    @Mock
    private SubscriptionService subscriptionService;
    @Mock
    private CreditService creditService;

    @InjectMocks
    private CreditManager creditManager;

    private static final String USER_ID = "user-1";

    @Nested
    @DisplayName("recordUsage")
    class RecordUsage {

        @Test
        @DisplayName("should delegate to subscriptionService with same args")
        void shouldDelegateToSubscriptionService() {
            creditManager.recordUsage(USER_ID, 5, true);

            verify(subscriptionService).recordUsage(USER_ID, 5, true);
        }

        @Test
        @DisplayName("should pass wasFast=false for Relax mode")
        void shouldPassFalseForRelax() {
            creditManager.recordUsage(USER_ID, 2, false);

            verify(subscriptionService).recordUsage(USER_ID, 2, false);
        }
    }

    @Nested
    @DisplayName("refundGeneration — the 'we'll refund credits' UX promise")
    class RefundGeneration {

        @Test
        @DisplayName("should refund wallet AND revert monthly quota on Fast failure")
        void shouldRefundWalletAndRevertQuotaForFast() {
            creditManager.refundGeneration(USER_ID, 5, true);

            verify(creditService).refund(eq(USER_ID), eq(5), eq(null), anyString());
            verify(subscriptionService).revertUsage(USER_ID, 5, true);
        }

        @Test
        @DisplayName("should refund wallet AND revert monthly quota on Relax failure")
        void shouldRefundWalletAndRevertQuotaForRelax() {
            creditManager.refundGeneration(USER_ID, 2, false);

            verify(creditService).refund(eq(USER_ID), eq(2), eq(null), anyString());
            verify(subscriptionService).revertUsage(USER_ID, 2, false);
        }

        @Test
        @DisplayName("should do nothing when creditsSpent <= 0")
        void shouldDoNothingWhenNoCreditsSpent() {
            creditManager.refundGeneration(USER_ID, 0, true);

            verify(creditService, never()).refund(anyString(), anyInt(), anyString(), anyString());
            verify(subscriptionService, never()).revertUsage(anyString(), anyInt(),
                    org.mockito.ArgumentMatchers.anyBoolean());
        }

        @Test
        @DisplayName("should do nothing when creditsSpent is negative")
        void shouldDoNothingForNegativeCredits() {
            creditManager.refundGeneration(USER_ID, -5, false);

            verify(creditService, never()).refund(anyString(), anyInt(), anyString(), anyString());
            verify(subscriptionService, never()).revertUsage(anyString(), anyInt(),
                    org.mockito.ArgumentMatchers.anyBoolean());
        }

        @Test
        @DisplayName("should do nothing when userId is null")
        void shouldDoNothingWhenUserIdIsNull() {
            creditManager.refundGeneration(null, 5, true);

            verify(creditService, never()).refund(anyString(), anyInt(), anyString(), anyString());
            verify(subscriptionService, never()).revertUsage(anyString(), anyInt(),
                    org.mockito.ArgumentMatchers.anyBoolean());
        }
    }
}
