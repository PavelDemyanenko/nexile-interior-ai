package com.designgen.billing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.designgen.billing.dto.request.UpgradePlanRequest;
import com.designgen.billing.model.Plan;
import com.designgen.billing.model.Subscription;
import com.designgen.billing.service.SubscriptionService;
import com.designgen.shared.security.CurrentUserProvider;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionController: plan changes without payment are admin-only")
class SubscriptionControllerTest {

    @Mock
    private SubscriptionService subscriptionService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private SubscriptionController controller;

    private static final UpgradePlanRequest STUDIO = new UpgradePlanRequest("STUDIO");

    @Test
    @DisplayName("a regular user cannot upgrade or downgrade")
    void regularUserForbidden() {
        when(currentUserProvider.hasRole("ADMIN")).thenReturn(false);

        assertThat(controller.upgrade(STUDIO).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.downgrade(new UpgradePlanRequest("START")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(subscriptionService, never()).upgrade(any(), any());
        verify(subscriptionService, never()).downgrade(any(), any());
    }

    @Test
    @DisplayName("an admin can change a plan")
    void adminAllowed() {
        when(currentUserProvider.hasRole("ADMIN")).thenReturn(true);
        when(currentUserProvider.getCurrentUserId()).thenReturn("admin-1");
        when(subscriptionService.upgrade("admin-1", Plan.STUDIO)).thenReturn(
                Subscription.builder().userId("admin-1").plan(Plan.STUDIO).status("ACTIVE")
                        .creditsPerMonth(800).creditsUsedThisMonth(0).build());

        assertThat(controller.upgrade(STUDIO).getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
