package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.billing.service.SubscriptionService;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;

@ExtendWith(MockitoExtension.class)
@DisplayName("QuotaValidator unit tests")
class QuotaValidatorTest {

    @Mock
    private SubscriptionService subscriptionService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private QuotaValidator quotaValidator;

    private static final String USER_ID = "user-1";

    @Nested
    @DisplayName("validateResolution")
    class ValidateResolution {

        @Test
        @DisplayName("should pass for null resolution")
        void shouldPassForNullResolution() {
            quotaValidator.validateResolution(USER_ID, null);

            verify(subscriptionService, never()).canGenerateAtResolution(any(), any());
        }

        @Test
        @DisplayName("should pass for 1K on any plan")
        void shouldPassFor1K() {
            when(subscriptionService.canGenerateAtResolution(USER_ID, Resolution.RES_1K)).thenReturn(true);

            quotaValidator.validateResolution(USER_ID, Resolution.RES_1K);
        }

        @Test
        @DisplayName("should throw RESOLUTION_NOT_ALLOWED when plan does not support 4K")
        void shouldThrowWhenPlanDoesNotSupport4K() {
            when(subscriptionService.canGenerateAtResolution(USER_ID, Resolution.RES_4K)).thenReturn(false);

            assertThatThrownBy(() -> quotaValidator.validateResolution(USER_ID, Resolution.RES_4K))
                    .isInstanceOf(BusinessException.class)
                    .extracting("code").isEqualTo(ErrorCodes.RESOLUTION_NOT_ALLOWED);
        }

        @Test
        @DisplayName("should throw RESOLUTION_NOT_ALLOWED for 4K without PREMIUM role even if plan supports it")
        void shouldThrowFor4KWithoutPremiumRole() {
            when(subscriptionService.canGenerateAtResolution(USER_ID, Resolution.RES_4K)).thenReturn(true);
            when(currentUserProvider.hasRole("PREMIUM")).thenReturn(false);

            assertThatThrownBy(() -> quotaValidator.validateResolution(USER_ID, Resolution.RES_4K))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("PREMIUM role required for 4K")
                    .extracting("code").isEqualTo(ErrorCodes.RESOLUTION_NOT_ALLOWED);
        }

        @Test
        @DisplayName("should pass for 4K with PREMIUM role and plan support")
        void shouldPassFor4KWithPremiumRole() {
            when(subscriptionService.canGenerateAtResolution(USER_ID, Resolution.RES_4K)).thenReturn(true);
            when(currentUserProvider.hasRole("PREMIUM")).thenReturn(true);

            quotaValidator.validateResolution(USER_ID, Resolution.RES_4K);
        }
    }

    @Nested
    @DisplayName("resolveEffectiveMode")
    class ResolveEffectiveMode {

        @Test
        @DisplayName("should keep the requested mode: Fast is never auto-downgraded to Relax")
        void shouldKeepRequestedMode() {
            QuotaValidator.QuotaResult fast = quotaValidator.resolveEffectiveMode(USER_ID, GenerationMode.FAST);
            QuotaValidator.QuotaResult relax = quotaValidator.resolveEffectiveMode(USER_ID, GenerationMode.RELAX);

            assertThat(fast.effectiveMode()).isEqualTo(GenerationMode.FAST);
            assertThat(fast.autoSwitched()).isFalse();
            assertThat(relax.effectiveMode()).isEqualTo(GenerationMode.RELAX);
            assertThat(relax.autoSwitched()).isFalse();
        }

        @Test
        @DisplayName("should pass a null mode through unchanged")
        void shouldPassNullThrough() {
            QuotaValidator.QuotaResult result = quotaValidator.resolveEffectiveMode(USER_ID, null);

            assertThat(result.effectiveMode()).isNull();
            assertThat(result.autoSwitched()).isFalse();
        }
    }
}
