package com.designgen.billing.service;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.billing.model.Plan;
import com.designgen.billing.model.Subscription;
import com.designgen.billing.model.TransactionType;
import com.designgen.billing.repository.SubscriptionRepository;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.UserRepository;
import com.designgen.domain.model.Resolution;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    @Value("${billing.subscription.period-days:30}")
    private int periodDays;

    private static final String ROLE_PREMIUM = "PREMIUM";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    private final SubscriptionRepository subscriptionRepository;
    private final CreditService creditService;
    private final UserRepository userRepository;

    @Transactional
    public Subscription getOrCreateSubscription(String userId) {
        return subscriptionRepository.findByUserId(userId)
                .orElseGet(() -> createDefaultSubscription(userId));
    }

    @Transactional
    public Subscription getCurrent(String userId) {
        return getOrCreateSubscription(userId);
    }

    @Transactional
    public Subscription upgrade(String userId, Plan newPlan) {
        return upgrade(userId, newPlan, null);
    }

    /**
     * @param periodEnd end of the paid period reported by provider, or {@code null} to fall back to
     *                  now + the configured period length.
     */
    @Transactional
    public Subscription upgrade(String userId, Plan newPlan, LocalDateTime periodEnd) {
        Subscription sub = getOrCreateSubscription(userId);
        Plan oldPlan = sub.getPlan();
        if (newPlan.isLowerThan(oldPlan) || newPlan == oldPlan) {
            throw new BusinessException(
                    "Cannot upgrade from " + oldPlan + " to " + newPlan + " (must be higher)",
                    ErrorCodes.INVALID_INPUT);
        }

        grantUpgradeCredits(userId, sub, newPlan);

        sub.setPlan(newPlan);
        sub.setCreditsPerMonth(newPlan.getCreditsPerMonth());
        // The wallet now holds the plan's full allowance (leftover + top-up), so usage restarts.
        sub.setCreditsUsedThisMonth(0);
        sub.setFastGenerationsUsedThisMonth(0);
        sub.setStatus(STATUS_ACTIVE);
        sub.setCurrentPeriodStart(LocalDateTime.now());
        sub.setCurrentPeriodEnd(periodEnd != null ? periodEnd : LocalDateTime.now().plusDays(periodDays));
        syncPremiumRole(userId, newPlan);
        Subscription saved = subscriptionRepository.save(sub);
        log.info("User {} upgraded from {} to {}", userId, oldPlan, newPlan);
        return saved;
    }

    @Transactional
    public Subscription downgrade(String userId, Plan newPlan) {
        Subscription sub = getOrCreateSubscription(userId);
        Plan oldPlan = sub.getPlan();
        if (newPlan.isHigherThan(oldPlan) || newPlan == oldPlan || newPlan == Plan.FREE) {
            throw new BusinessException(
                    "Cannot downgrade from " + oldPlan + " to " + newPlan + " (must be lower)",
                    ErrorCodes.INVALID_INPUT);
        }

        sub.setPlan(newPlan);
        sub.setCreditsPerMonth(newPlan.getCreditsPerMonth());
        if (sub.getCreditsUsedThisMonth() > sub.getCreditsPerMonth()) {
            sub.setCreditsUsedThisMonth(sub.getCreditsPerMonth());
        }
        sub.setCurrentPeriodEnd(LocalDateTime.now().plusDays(periodDays));
        syncPremiumRole(userId, newPlan);
        Subscription saved = subscriptionRepository.save(sub);
        log.info("User {} downgraded from {} to {}", userId, oldPlan, newPlan);
        return saved;
    }

    @Transactional
    public boolean canGenerateAtResolution(String userId, Resolution resolution) {
        if (resolution == null) {
            return true;
        }
        Subscription sub = getOrCreateSubscription(userId);
        Resolution maxRes = sub.getPlan().getMaxResolution();
        if (Resolution.RES_4K == resolution) {
            return Resolution.RES_4K == maxRes;
        }
        return true;
    }

    @Transactional
    public UsageStats getUsage(String userId) {
        Subscription sub = getOrCreateSubscription(userId);
        int fastRemaining = Math.max(0, sub.getPlan().getFastLimit() - sub.getFastGenerationsUsedThisMonth());
        int creditsRemaining = Math.max(0, sub.getCreditsPerMonth() - sub.getCreditsUsedThisMonth());
        return new UsageStats(
                sub.getPlan().name(),
                sub.getCreditsPerMonth(),
                sub.getCreditsUsedThisMonth(),
                creditsRemaining,
                sub.getPlan().getFastLimit(),
                sub.getFastGenerationsUsedThisMonth(),
                fastRemaining,
                sub.getPlan().getMaxResolution().getCode(),
                sub.getStatus(),
                sub.getCurrentPeriodEnd(),
                creditService.getBalance(userId));
    }

    @Transactional
    public void recordUsage(String userId, int creditsSpent, boolean wasFast) {
        Subscription sub = getOrCreateSubscription(userId);
        sub.setCreditsUsedThisMonth(sub.getCreditsUsedThisMonth() + creditsSpent);
        if (wasFast) {
            sub.setFastGenerationsUsedThisMonth(sub.getFastGenerationsUsedThisMonth() + 1);
        }
        subscriptionRepository.save(sub);
    }

    @Transactional
    public void revertUsage(String userId, int creditsSpent, boolean wasFast) {
        Subscription sub = getOrCreateSubscription(userId);
        sub.setCreditsUsedThisMonth(Math.max(0, sub.getCreditsUsedThisMonth() - creditsSpent));
        if (wasFast) {
            sub.setFastGenerationsUsedThisMonth(Math.max(0, sub.getFastGenerationsUsedThisMonth() - 1));
        }
        subscriptionRepository.save(sub);
    }

    /**
     * A paid renewal of the same plan (provider charged the user again): burns whatever is left of
     * the previous period's subscription credits, grants the plan's allowance and moves the period
     * end to what provider reports. Credits from purchased packs are never burned.
     */
    @Transactional
    public Subscription renew(String userId, Plan plan, LocalDateTime periodEnd) {
        Subscription sub = getOrCreateSubscription(userId);
        burnUnusedSubscriptionCredits(userId, sub, "Subscription period ended");
        creditService.grant(userId, plan.getCreditsPerMonth(), "Subscription renewal " + plan);
        sub.setPlan(plan);
        sub.setCreditsPerMonth(plan.getCreditsPerMonth());
        sub.setCreditsUsedThisMonth(0);
        sub.setFastGenerationsUsedThisMonth(0);
        sub.setStatus(STATUS_ACTIVE);
        sub.setCurrentPeriodStart(LocalDateTime.now());
        sub.setCurrentPeriodEnd(periodEnd != null ? periodEnd : LocalDateTime.now().plusDays(periodDays));
        syncPremiumRole(userId, plan);
        log.info("User {} renewed {}", userId, plan);
        return subscriptionRepository.save(sub);
    }

    /** Updates status/period end from provider without touching credits (nightly reconciliation). */
    @Transactional
    public Subscription syncFromProvider(String userId, String status, LocalDateTime periodEnd) {
        Subscription sub = getOrCreateSubscription(userId);
        sub.setStatus(status);
        if (periodEnd != null) {
            sub.setCurrentPeriodEnd(periodEnd);
        }
        return subscriptionRepository.save(sub);
    }

    /**
     * Ends a paid subscription (lapsed period or provider refund): burns the unused subscription
     * credits, drops to {@link Plan#FREE} and revokes PREMIUM.
     */
    @Transactional
    public Subscription endSubscription(String userId, String status, String reason) {
        Subscription sub = getOrCreateSubscription(userId);
        burnUnusedSubscriptionCredits(userId, sub, reason);
        sub.setPlan(Plan.FREE);
        sub.setCreditsPerMonth(0);
        sub.setCreditsUsedThisMonth(0);
        sub.setFastGenerationsUsedThisMonth(0);
        sub.setStatus(status);
        syncPremiumRole(userId, Plan.FREE);
        log.info("User {} subscription ended ({}): {}", userId, status, reason);
        return subscriptionRepository.save(sub);
    }

    @Transactional(readOnly = true)
    public java.util.List<Subscription> findPaid() {
        return subscriptionRepository.findAll().stream().filter(sub -> sub.getPlan().isPaid()).toList();
    }

    private void burnUnusedSubscriptionCredits(String userId, Subscription sub, String reason) {
        // Subscription credits are spent first, so what is left of them is allowance minus usage.
        int leftover = Math.max(0, sub.getCreditsPerMonth() - sub.getCreditsUsedThisMonth());
        creditService.burn(userId, leftover, TransactionType.EXPIRE, reason);
    }

    private void syncPremiumRole(String userId, Plan plan) {
        userRepository.findByUserId(userId).ifPresent(user -> {
            boolean shouldHavePremium = plan == Plan.PROFI || plan == Plan.STUDIO;
            boolean hasPremium = user.hasRole(ROLE_PREMIUM);
            if (shouldHavePremium && !hasPremium) {
                user.addRole(ROLE_PREMIUM);
                userRepository.save(user);
                log.info("Granted PREMIUM role to user {} (plan: {})", userId, plan);
            } else if (!shouldHavePremium && hasPremium) {
                user.removeRole(ROLE_PREMIUM);
                userRepository.save(user);
                log.info("Revoked PREMIUM role from user {} (plan: {})", userId, plan);
            }
        });
    }

    private void grantUpgradeCredits(String userId, Subscription sub, Plan newPlan) {
        int remainingCredits = sub.getCreditsPerMonth() - sub.getCreditsUsedThisMonth();
        int creditDifference = newPlan.getCreditsPerMonth() - remainingCredits;
        if (creditDifference > 0) {
            creditService.grant(userId, creditDifference, "Upgrade to " + newPlan);
        }
    }

    private Subscription createDefaultSubscription(String userId) {
        log.info("Creating FREE subscription for user {}", userId);
        Subscription sub = Subscription.builder()
                .userId(userId)
                .plan(Plan.FREE)
                .status(STATUS_ACTIVE)
                .creditsPerMonth(0)
                .creditsUsedThisMonth(0)
                .currentPeriodStart(LocalDateTime.now())
                .build();
        return subscriptionRepository.save(sub);
    }

    public record UsageStats(
            String plan,
            int creditsPerMonth,
            int creditsUsedThisMonth,
            int creditsRemaining,
            int fastLimit,
            int fastGenerationsUsed,
            int fastRemaining,
            String maxResolution,
            String status,
            LocalDateTime periodEnd,
            int walletBalance) {
    }
}
