package com.designgen.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderResponse {
  private String orderId;
  private String userId;
  private String taskId;
  private List<OrderItemResponse> items;
  private BigDecimal totalAmount;
  private String status;
  private String shippingAddress;
  private String notes;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private LocalDateTime paidAt;
  private LocalDateTime shippedAt;
  private LocalDateTime deliveredAt;
}
