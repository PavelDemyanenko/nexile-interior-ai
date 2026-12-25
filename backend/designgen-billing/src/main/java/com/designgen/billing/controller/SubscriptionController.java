package com.designgen.billing.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.billing.dto.request.UpgradePlanRequest;
import com.designgen.billing.dto.response.SubscriptionResponse;
import com.designgen.billing.dto.response.UsageStatsResponse;
import com.designgen.billing.model.Plan;
import com.designgen.billing.model.Subscription;
import com.designgen.billing.service.SubscriptionService;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/subscription")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/plan")
    public ResponseEntity<SubscriptionResponse> getCurrentPlan() {
        String userId = currentUserProvider.getCurrentUserId();
        Subscription sub = subscriptionService.getCurrent(userId);
        return ResponseEntity.ok(SubscriptionResponse.from(sub));
    }

    /**
     * Manual/support plan change - NOT a purchase endpoint. Paying users get their plan only from
     * a provider-verified invoice ({@code PurchaseController}); this used to be callable by
     * any authenticated user and switched plans (and granted credits) with no payment at all, so
     * it is restricted to admins.
     */
    @PostMapping("/upgrade")
    public ResponseEntity<SubscriptionResponse> upgrade(@Valid @RequestBody UpgradePlanRequest request) {
        if (!currentUserProvider.hasRole("ADMIN")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        String userId = currentUserProvider.getCurrentUserId();
        Plan newPlan = Plan.valueOf(request.getPlanName().toUpperCase());
        Subscription sub = subscriptionService.upgrade(userId, newPlan);
        return ResponseEntity.ok(SubscriptionResponse.from(sub));
    }

    @PostMapping("/downgrade")
    public ResponseEntity<SubscriptionResponse> downgrade(@Valid @RequestBody UpgradePlanRequest request) {
        if (!currentUserProvider.hasRole("ADMIN")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        String userId = currentUserProvider.getCurrentUserId();
        Plan newPlan = Plan.valueOf(request.getPlanName().toUpperCase());
        Subscription sub = subscriptionService.downgrade(userId, newPlan);
        return ResponseEntity.ok(SubscriptionResponse.from(sub));
    }

    @GetMapping("/usage")
    public ResponseEntity<UsageStatsResponse> getUsage() {
        String userId = currentUserProvider.getCurrentUserId();
        SubscriptionService.UsageStats stats = subscriptionService.getUsage(userId);
        return ResponseEntity.ok(UsageStatsResponse.builder()
                .plan(stats.plan())
                .creditsPerMonth(stats.creditsPerMonth())
                .creditsUsedThisMonth(stats.creditsUsedThisMonth())
                .creditsRemaining(stats.creditsRemaining())
                .fastLimit(stats.fastLimit())
                .fastGenerationsUsed(stats.fastGenerationsUsed())
                .fastRemaining(stats.fastRemaining())
                .maxResolution(stats.maxResolution())
                .status(stats.status())
                .periodEnd(stats.periodEnd())
                .walletBalance(stats.walletBalance())
                .build());
    }
}
