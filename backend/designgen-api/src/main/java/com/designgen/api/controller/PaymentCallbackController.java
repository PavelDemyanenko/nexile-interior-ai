package com.designgen.api.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.application.service.PurchaseProcessor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Provider-agnostic purchase webhook. A store's server-to-server notification is configured to call
 * {@code /api/v1/internal/payment-callback/<secret>}; the shared secret in the path authenticates
 * the caller (the route is otherwise open, see {@code SecurityConfig} {@code /api/v1/internal/**}).
 *
 * <p>The body carries only an {@code invoiceId}. It is treated purely as a trigger: the actual
 * grant decision is made by {@link PurchaseProcessor}, which re-fetches the authoritative invoice
 * state from the payment provider's own API. A notification with no invoice id is a connectivity
 * check and is answered without side effects.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/internal/payment-callback")
@RequiredArgsConstructor
public class PaymentCallbackController {

    private final PurchaseProcessor purchaseProcessor;

    @Value("${billing.callback-secret:}")
    private String callbackSecret;

    public record CallbackRequest(String invoiceId) {
    }

    @PostMapping("/{secret}")
    public ResponseEntity<Void> onNotification(@PathVariable String secret, @RequestBody CallbackRequest body) {
        if (callbackSecret == null || callbackSecret.isBlank()) {
            log.error("Payment callback received but billing.callback-secret is not configured");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        if (!callbackSecret.equals(secret)) {
            log.warn("Payment callback received with an invalid secret");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (body == null || body.invoiceId() == null || body.invoiceId().isBlank()) {
            log.info("Payment callback with no invoiceId - connectivity check, nothing to verify");
            return ResponseEntity.ok().build();
        }
        try {
            purchaseProcessor.processInvoice(body.invoiceId(), null);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("Error processing payment callback for invoice {}", body.invoiceId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
