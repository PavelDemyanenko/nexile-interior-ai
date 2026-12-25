package com.designgen.billing.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One row per provider invoice, keyed uniquely on {@code invoiceId}. This is what makes crediting
 * idempotent: the client-triggered confirm endpoint and the async webhook can both race to process
 * the same invoice (e.g. app killed right after purchase, then the webhook arrives) - whichever
 * gets here first wins, the other is a no-op.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "purchase", schema = "designgen")
public class Purchase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "invoice_id", nullable = false, unique = true, length = 64)
    private String invoiceId;

    @Column(name = "purchase_id", length = 64)
    private String purchaseId;

    @Column(name = "order_id", length = 64)
    private String orderId;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "product_id", nullable = false, length = 64)
    private String productId;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_type", nullable = false, length = 20)
    private StoreProduct.StoreProductType productType;

    @Column(name = "credits_granted")
    private Integer creditsGranted;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Plan plan;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private boolean sandbox;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;
}
