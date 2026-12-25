package com.designgen.domain.model;

import java.math.BigDecimal;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "order_item", schema = "designgen")
public class OrderItem {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false, length = 50)
  private String productId;

  @NotBlank
  @Column(nullable = false, length = 200)
  private String productName;

  @Positive
  @Builder.Default
  @Column(nullable = false)
  private Integer quantity = 1;

  @PositiveOrZero
  @Column(nullable = false)
  private BigDecimal price;

  @PositiveOrZero
  @Column(nullable = false)
  private BigDecimal subtotal;

  @Column(columnDefinition = "TEXT")
  private String customizations;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "order_id")
  private Order order;

  public void calculateSubtotal() {
    this.subtotal = price.multiply(BigDecimal.valueOf(quantity));
  }
}
