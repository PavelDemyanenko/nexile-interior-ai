package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.api.dto.request.ConfirmPurchaseRequest;
import com.designgen.api.dto.response.PurchaseResultResponse;
import com.designgen.application.service.PurchaseProcessor;
import com.designgen.billing.dto.response.SubscriptionResponse;
import com.designgen.billing.service.CreditService;
import com.designgen.billing.service.SubscriptionService;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Called by the mobile client right after a Payment purchase succeeds on-device. Only ever
 * takes an {@code invoiceId} - the amount/plan granted is looked up server-side from provider's own
 * API response for that invoice (see {@link PurchaseProcessor}), never trusted from this
 * request body. The server notification webhook (PaymentCallbackController) reaches the same
 * processor independently, so a purchase is still granted even if the app is killed right after
 * paying and never gets to call this endpoint.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class PurchaseController {

    private final PurchaseProcessor purchaseProcessor;
    private final CreditService creditService;
    private final SubscriptionService subscriptionService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping("/purchases")
    public ResponseEntity<PurchaseResultResponse> confirm(
            @Valid @RequestBody ConfirmPurchaseRequest request) {
        String userId = currentUserProvider.getCurrentUserId();
        purchaseProcessor.processInvoice(request.getInvoiceId(), userId);

        int balance = creditService.getBalance(userId);
        SubscriptionResponse subscription = SubscriptionResponse.from(subscriptionService.getCurrent(userId));
        return ResponseEntity.ok(PurchaseResultResponse.builder()
                .balance(balance)
                .subscription(subscription)
                .build());
    }
}
