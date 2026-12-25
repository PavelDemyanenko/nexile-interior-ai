package com.designgen.api.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderRequest {

  @NotBlank(message = "Task ID is required")
  private String taskId;

  @NotNull(message = "Items are required")
  private List<OrderItemRequest> items;

  private String shippingAddress;

  private String notes;
}
