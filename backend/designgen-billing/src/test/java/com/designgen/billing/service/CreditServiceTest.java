package com.designgen.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.billing.model.CreditAccount;
import com.designgen.billing.model.CreditTransaction;
import com.designgen.billing.repository.CreditAccountRepository;
import com.designgen.billing.repository.CreditTransactionRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("CreditService unit tests")
class CreditServiceTest {

    @Mock
    private CreditAccountRepository creditAccountRepository;
    @Mock
    private CreditTransactionRepository creditTransactionRepository;

    @InjectMocks
    private CreditService creditService;

    private static final String USER_ID = "user-1";
    private static final String TASK_ID = "task-1";
    private static final int STARTER_BALANCE = 10;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(creditService, "starterBalance", STARTER_BALANCE);
    }

    private CreditAccount accountWithBalance(int balance) {
        CreditAccount account = CreditAccount.builder()
                .userId(USER_ID)
                .balance(balance)
                .build();
        account.setVersion(0);
        return account;
    }

    @Nested
    @DisplayName("spend")
    class Spend {

        @Test
        @DisplayName("should return true and deduct balance on success")
        void shouldDeductBalanceOnSuccess() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(100)));
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            boolean result = creditService.spend(USER_ID, 30, TASK_ID, "test spend");

            assertThat(result).isTrue();
            verify(creditAccountRepository).save(any(CreditAccount.class));
            verify(creditTransactionRepository).save(any(CreditTransaction.class));
        }

        @Test
        @DisplayName("should return false when insufficient balance")
        void shouldReturnFalseWhenInsufficient() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(5)));

            boolean result = creditService.spend(USER_ID, 10, TASK_ID, "test spend");

            assertThat(result).isFalse();
            verify(creditAccountRepository, never()).save(any(CreditAccount.class));
            verify(creditTransactionRepository, never()).save(any());
        }

        @Test
        @DisplayName("should return true for amount <= 0 without touching account")
        void shouldReturnTrueForZeroOrNegativeAmount() {
            boolean result = creditService.spend(USER_ID, 0, TASK_ID, "zero spend");
            assertThat(result).isTrue();

            boolean result2 = creditService.spend(USER_ID, -5, TASK_ID, "negative spend");
            assertThat(result2).isTrue();

            verify(creditAccountRepository, never()).findByUserId(any());
            verify(creditAccountRepository, never()).save(any());
        }

        @Test
        @DisplayName("should create account when user has none")
        void shouldCreateAccountWhenMissing() {
            when(creditAccountRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            boolean result = creditService.spend(USER_ID, 5, TASK_ID, "test spend");

            assertThat(result).isTrue();
            verify(creditAccountRepository, atLeastOnce()).save(any(CreditAccount.class));
            verify(creditTransactionRepository).save(any(CreditTransaction.class));
        }
    }

    @Nested
    @DisplayName("refund")
    class Refund {

        @Test
        @DisplayName("should add credits back to balance")
        void shouldAddCreditsBack() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(50)));
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            creditService.refund(USER_ID, 20, TASK_ID, "test refund");

            verify(creditAccountRepository).save(any(CreditAccount.class));
            verify(creditTransactionRepository).save(any(CreditTransaction.class));
        }

        @Test
        @DisplayName("should do nothing for amount <= 0")
        void shouldDoNothingForZeroOrNegative() {
            creditService.refund(USER_ID, 0, TASK_ID, "zero refund");
            creditService.refund(USER_ID, -5, TASK_ID, "negative refund");

            verify(creditAccountRepository, never()).findByUserId(any());
            verify(creditAccountRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("purchase")
    class Purchase {

        @Test
        @DisplayName("should add credits to balance")
        void shouldAddCreditsOnPurchase() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(50)));
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            creditService.purchase(USER_ID, 100, "test purchase");

            verify(creditAccountRepository).save(any(CreditAccount.class));
            verify(creditTransactionRepository).save(any(CreditTransaction.class));
        }
    }

    @Nested
    @DisplayName("grant")
    class Grant {

        @Test
        @DisplayName("should add credits to balance")
        void shouldAddCreditsOnGrant() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(10)));
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            creditService.grant(USER_ID, 50, "monthly grant");

            verify(creditAccountRepository).save(any(CreditAccount.class));
            verify(creditTransactionRepository).save(any(CreditTransaction.class));
        }
    }

    @Nested
    @DisplayName("hasEnoughCredits")
    class HasEnoughCredits {

        @Test
        @DisplayName("should return true when balance >= amount")
        void shouldReturnTrueWhenSufficient() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(50)));

            assertThat(creditService.hasEnoughCredits(USER_ID, 50)).isTrue();
            assertThat(creditService.hasEnoughCredits(USER_ID, 30)).isTrue();
        }

        @Test
        @DisplayName("should return false when balance < amount")
        void shouldReturnFalseWhenInsufficient() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(5)));

            assertThat(creditService.hasEnoughCredits(USER_ID, 10)).isFalse();
        }

        @Test
        @DisplayName("should return starter balance when account missing (read-only)")
        void shouldReturnStarterBalanceWhenAccountMissing() {
            when(creditAccountRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            assertThat(creditService.hasEnoughCredits(USER_ID, STARTER_BALANCE)).isTrue();
            assertThat(creditService.hasEnoughCredits(USER_ID, STARTER_BALANCE + 1)).isFalse();
            verify(creditAccountRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("getBalance")
    class GetBalance {

        @Test
        @DisplayName("should return actual balance for existing account")
        void shouldReturnActualBalance() {
            when(creditAccountRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(accountWithBalance(42)));

            assertThat(creditService.getBalance(USER_ID)).isEqualTo(42);
        }

        @Test
        @DisplayName("should return starter balance for missing account (read-only stub)")
        void shouldReturnStarterBalanceForMissingAccount() {
            when(creditAccountRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            assertThat(creditService.getBalance(USER_ID)).isEqualTo(STARTER_BALANCE);
            verify(creditAccountRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("burn")
    class Burn {

        @Test
        @DisplayName("removes the requested amount and logs a transaction")
        void burnsAmount() {
            CreditAccount account = accountWithBalance(100);
            when(creditAccountRepository.findByUserId(USER_ID)).thenReturn(Optional.of(account));
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            int burned = creditService.burn(USER_ID, 30, com.designgen.billing.model.TransactionType.EXPIRE, "x");

            assertThat(burned).isEqualTo(30);
            assertThat(account.getBalance()).isEqualTo(70);
            verify(creditTransactionRepository).save(any(CreditTransaction.class));
        }

        @Test
        @DisplayName("never takes the balance below zero")
        void cappedAtBalance() {
            CreditAccount account = accountWithBalance(20);
            when(creditAccountRepository.findByUserId(USER_ID)).thenReturn(Optional.of(account));
            when(creditAccountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            int burned = creditService.burn(USER_ID, 500, com.designgen.billing.model.TransactionType.CLAWBACK, "x");

            assertThat(burned).isEqualTo(20);
            assertThat(account.getBalance()).isZero();
        }

        @Test
        @DisplayName("empty balance burns nothing and records nothing")
        void nothingToBurn() {
            when(creditAccountRepository.findByUserId(USER_ID)).thenReturn(Optional.of(accountWithBalance(0)));

            assertThat(creditService.burn(USER_ID, 10, com.designgen.billing.model.TransactionType.EXPIRE, "x")).isZero();
            verify(creditTransactionRepository, never()).save(any());
        }
    }
}
