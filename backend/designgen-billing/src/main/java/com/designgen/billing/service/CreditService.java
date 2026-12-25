package com.designgen.billing.service;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.billing.model.CreditAccount;
import com.designgen.billing.model.CreditTransaction;
import com.designgen.billing.model.TransactionType;
import com.designgen.billing.repository.CreditAccountRepository;
import com.designgen.billing.repository.CreditTransactionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditService {

    @Value("${billing.credits.starter-balance:0}")
    private int starterBalance;

    private final CreditAccountRepository creditAccountRepository;
    private final CreditTransactionRepository creditTransactionRepository;

    @Retryable(
            retryFor = ObjectOptimisticLockingFailureException.class,
            maxAttemptsExpression = "${billing.retry.max-attempts:3}",
            backoff = @Backoff(
                    delayExpression = "${billing.retry.delay-ms:50}",
                    multiplierExpression = "${billing.retry.multiplier:2.0}"))
    @Transactional
    public boolean spend(String userId, int amount, String taskId, String description) {
        if (amount <= 0) {
            return true;
        }
        CreditAccount account = getOrCreateAccount(userId);
        if (account.getBalance() < amount) {
            log.warn("Insufficient credits for user {}: balance={}, need={}", userId, account.getBalance(), amount);
            return false;
        }
        account.setBalance(account.getBalance() - amount);
        creditAccountRepository.save(account);
        recordTransaction(userId, -amount, TransactionType.SPEND, taskId, description);
        log.info("Spent {} credits for user {}, balance now {}", amount, userId, account.getBalance());
        return true;
    }

    @Retryable(
            retryFor = ObjectOptimisticLockingFailureException.class,
            maxAttemptsExpression = "${billing.retry.max-attempts:3}",
            backoff = @Backoff(
                    delayExpression = "${billing.retry.delay-ms:50}",
                    multiplierExpression = "${billing.retry.multiplier:2.0}"))
    @Transactional
    public void refund(String userId, int amount, String taskId, String description) {
        if (amount <= 0) {
            return;
        }
        CreditAccount account = getOrCreateAccount(userId);
        account.setBalance(account.getBalance() + amount);
        creditAccountRepository.save(account);
        recordTransaction(userId, amount, TransactionType.REFUND, taskId, description);
        log.info("Refunded {} credits for user {}, balance now {}", amount, userId, account.getBalance());
    }

    @Retryable(
            retryFor = ObjectOptimisticLockingFailureException.class,
            maxAttemptsExpression = "${billing.retry.max-attempts:3}",
            backoff = @Backoff(
                    delayExpression = "${billing.retry.delay-ms:50}",
                    multiplierExpression = "${billing.retry.multiplier:2.0}"))
    @Transactional
    public void purchase(String userId, int amount, String description) {
        CreditAccount account = getOrCreateAccount(userId);
        account.setBalance(account.getBalance() + amount);
        creditAccountRepository.save(account);
        recordTransaction(userId, amount, TransactionType.PURCHASE, null, description);
        log.info("User {} purchased {} credits, balance now {}", userId, amount, account.getBalance());
    }

    @Retryable(
            retryFor = ObjectOptimisticLockingFailureException.class,
            maxAttemptsExpression = "${billing.retry.max-attempts:3}",
            backoff = @Backoff(
                    delayExpression = "${billing.retry.delay-ms:50}",
                    multiplierExpression = "${billing.retry.multiplier:2.0}"))
    @Transactional
    public void grant(String userId, int amount, String description) {
        CreditAccount account = getOrCreateAccount(userId);
        account.setBalance(account.getBalance() + amount);
        creditAccountRepository.save(account);
        recordTransaction(userId, amount, TransactionType.GRANT, null, description);
    }

    /**
     * Removes up to {@code amount} credits (never taking the balance below zero) and logs it as
     * {@code type}. Returns how many were actually removed.
     */
    @Retryable(
            retryFor = ObjectOptimisticLockingFailureException.class,
            maxAttemptsExpression = "${billing.retry.max-attempts:3}",
            backoff = @Backoff(
                    delayExpression = "${billing.retry.delay-ms:50}",
                    multiplierExpression = "${billing.retry.multiplier:2.0}"))
    @Transactional
    public int burn(String userId, int amount, TransactionType type, String description) {
        if (amount <= 0) {
            return 0;
        }
        CreditAccount account = getOrCreateAccount(userId);
        int burned = Math.min(amount, Math.max(0, account.getBalance()));
        if (burned == 0) {
            return 0;
        }
        account.setBalance(account.getBalance() - burned);
        creditAccountRepository.save(account);
        recordTransaction(userId, -burned, type, null, description);
        log.info("Burned {} credits ({}) for user {}, balance now {}", burned, type, userId, account.getBalance());
        return burned;
    }

    @Transactional(readOnly = true)
    public boolean hasEnoughCredits(String userId, int amount) {
        return getOrCreateAccountReadOnly(userId).getBalance() >= amount;
    }

    @Transactional(readOnly = true)
    public int getBalance(String userId) {
        return getOrCreateAccountReadOnly(userId).getBalance();
    }

    private CreditAccount getOrCreateAccount(String userId) {
        return creditAccountRepository.findByUserId(userId)
                .orElseGet(() -> {
                    log.info("Creating credit account for user {}", userId);
                    CreditAccount newAccount = CreditAccount.builder()
                            .userId(userId)
                            .balance(starterBalance)
                            .build();
                    newAccount.setVersion(0);
                    return creditAccountRepository.save(newAccount);
                });
    }

    private CreditAccount getOrCreateAccountReadOnly(String userId) {
        return creditAccountRepository.findByUserId(userId)
                .orElseGet(() -> CreditAccount.builder()
                        .userId(userId)
                        .balance(starterBalance)
                        .build());
    }

    private void recordTransaction(
            String userId, int amount, TransactionType type, String taskId, String description) {
        CreditTransaction tx = CreditTransaction.builder()
                .userId(userId)
                .amount(amount)
                .type(type)
                .description(description)
                .taskId(taskId)
                .build();
        creditTransactionRepository.save(tx);
    }
}