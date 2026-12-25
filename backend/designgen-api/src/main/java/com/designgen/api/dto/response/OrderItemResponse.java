package com.designgen.api.dto.response;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderItemResponse {
  private String productId;
  private String productName;
  private Integer quantity;
  private BigDecimal price;
  private BigDecimal subtotal;
  private String customizations;
}
