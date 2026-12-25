package com.designgen.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.billing.model.Plan;
import com.designgen.billing.model.Subscription;
import com.designgen.billing.model.TransactionType;
import com.designgen.billing.repository.SubscriptionRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.shared.exception.BusinessException;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionService unit tests")
class SubscriptionServiceTest {

    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private CreditService creditService;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private SubscriptionService service;

    private static final String USER_ID = "user-1";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "periodDays", 30);
        org.mockito.Mockito.lenient().when(subscriptionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Subscription existing(Plan plan, int used) {
        Subscription sub = Subscription.builder().userId(USER_ID).plan(plan).status("ACTIVE")
                .creditsPerMonth(plan.getCreditsPerMonth()).creditsUsedThisMonth(used)
                .currentPeriodStart(LocalDateTime.now().minusDays(30))
                .currentPeriodEnd(LocalDateTime.now().minusDays(1)).build();
        when(subscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        return sub;
    }

    @Test
    @DisplayName("new user gets FREE with no credit grant")
    void newUserIsFreeWithoutGrant() {
        when(subscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        Subscription sub = service.getOrCreateSubscription(USER_ID);

        assertThat(sub.getPlan()).isEqualTo(Plan.FREE);
        assertThat(sub.getCreditsPerMonth()).isZero();
        verify(creditService, never()).grant(anyString(), anyInt(), anyString());
    }

    @Test
    @DisplayName("renew burns leftover subscription credits, then grants the new allowance")
    void renewBurnsLeftoverThenGrants() {
        Subscription sub = existing(Plan.PROFI, 100);
        LocalDateTime end = LocalDateTime.now().plusDays(30);

        service.renew(USER_ID, Plan.PROFI, end);

        verify(creditService).burn(eq(USER_ID), eq(200), eq(TransactionType.EXPIRE), anyString());
        verify(creditService).grant(eq(USER_ID), eq(300), anyString());
        assertThat(sub.getCreditsUsedThisMonth()).isZero();
        assertThat(sub.getCurrentPeriodEnd()).isEqualTo(end);
        assertThat(sub.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("ending a subscription burns leftover credits and drops to FREE")
    void endSubscriptionDropsToFree() {
        Subscription sub = existing(Plan.STUDIO, 700);

        service.endSubscription(USER_ID, SubscriptionService.STATUS_EXPIRED, "lapsed");

        verify(creditService).burn(eq(USER_ID), eq(100), eq(TransactionType.EXPIRE), anyString());
        verify(creditService, never()).grant(anyString(), anyInt(), anyString());
        assertThat(sub.getPlan()).isEqualTo(Plan.FREE);
        assertThat(sub.getCreditsPerMonth()).isZero();
        assertThat(sub.getStatus()).isEqualTo("EXPIRED");
    }

    @Test
    @DisplayName("upgrade from FREE grants the full allowance and uses provider's period end")
    void upgradeFromFree() {
        Subscription sub = existing(Plan.FREE, 0);
        LocalDateTime end = LocalDateTime.now().plusDays(31);

        service.upgrade(USER_ID, Plan.START, end);

        verify(creditService).grant(eq(USER_ID), eq(80), anyString());
        assertThat(sub.getPlan()).isEqualTo(Plan.START);
        assertThat(sub.getCurrentPeriodEnd()).isEqualTo(end);
    }

    @Test
    @DisplayName("downgrade into FREE is not allowed (only via expiry)")
    void downgradeToFreeRejected() {
        existing(Plan.PROFI, 0);

        assertThatThrownBy(() -> service.downgrade(USER_ID, Plan.FREE)).isInstanceOf(BusinessException.class);
    }
}
