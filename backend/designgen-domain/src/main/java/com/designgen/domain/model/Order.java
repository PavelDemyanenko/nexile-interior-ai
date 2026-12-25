package com.designgen.domain.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "customer_order", schema = "designgen")
public class Order {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false, unique = true, length = 36)
  private String orderId;

  @NotBlank
  @Column(nullable = false, length = 64)
  private String userId;

  @NotBlank
  @Column(nullable = false, length = 36)
  private String taskId;

  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
  @Builder.Default
  private List<OrderItem> items = new ArrayList<>();

  @PositiveOrZero
  @Builder.Default
  @Column(nullable = false)
  private BigDecimal totalAmount = BigDecimal.ZERO;

  @NotBlank
  @Column(nullable = false, length = 20)
  private String status;

  @Column(length = 500)
  private String shippingAddress;

  @Column(length = 500)
  private String notes;

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(nullable = false)
  private LocalDateTime updatedAt;

  private LocalDateTime paidAt;
  private LocalDateTime shippedAt;
  private LocalDateTime deliveredAt;

  public void addItem(OrderItem item) {
    item.setOrder(this);
    items.add(item);
    recalculateTotal();
  }

  public void recalculateTotal() {
    this.totalAmount =
        items.stream().map(OrderItem::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  public void markAsPaid() {
    this.status = "PAID";
    this.paidAt = LocalDateTime.now();
  }

  public void cancel() {
    this.status = "CANCELLED";
  }
}
