package com.designgen.billing.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.billing.dto.request.PurchaseCreditsRequest;
import com.designgen.billing.dto.response.CreditBalanceResponse;
import com.designgen.billing.dto.response.PurchaseCreditsResponse;
import com.designgen.billing.service.CreditService;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/credits")
@RequiredArgsConstructor
public class CreditsController {

    private final CreditService creditService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/balance")
    public ResponseEntity<CreditBalanceResponse> getBalance() {
        String userId = currentUserProvider.getCurrentUserId();
        int balance = creditService.getBalance(userId);
        return ResponseEntity.ok(CreditBalanceResponse.of(userId, balance));
    }

    /**
     * Manual/support credit grant - NOT a real purchase endpoint. Real purchases go through
     * {@code PurchaseController}, which only grants an amount looked up server-side from a
     * provider-verified {@code invoiceId}. This endpoint used to accept a client-supplied amount
     * with no verification at all, so it's now restricted to admins.
     */
    @PostMapping("/purchase")
    public ResponseEntity<PurchaseCreditsResponse> purchase(@Valid @RequestBody PurchaseCreditsRequest request) {
        if (!currentUserProvider.hasRole("ADMIN")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        String userId = currentUserProvider.getCurrentUserId();
        creditService.purchase(userId, request.getAmount(), request.getDescription());
        int newBalance = creditService.getBalance(userId);
        return ResponseEntity.ok(PurchaseCreditsResponse.of(userId, request.getAmount(), newBalance));
    }
}
