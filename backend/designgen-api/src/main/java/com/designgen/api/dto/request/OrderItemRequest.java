package com.designgen.api.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderItemRequest {

  @NotBlank(message = "Product ID is required")
  private String productId;

  @NotBlank(message = "Product name is required")
  private String productName;

  @Positive(message = "Quantity must be positive")
  private Integer quantity;

  @Positive(message = "Price must be positive")
  private BigDecimal price;

  private String customizations;
}
