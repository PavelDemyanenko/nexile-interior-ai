package com.designgen.api.mapper;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.designgen.api.dto.response.OrderItemResponse;
import com.designgen.api.dto.response.OrderResponse;
import com.designgen.domain.model.Order;
import com.designgen.domain.model.OrderItem;

/** Маппер для преобразования между Order сущностями и DTO. */
@Component
public class OrderMapper {

  public OrderResponse toResponse(Order order) {
    if (order == null) {
      return null;
    }

    return OrderResponse.builder()
        .orderId(order.getOrderId())
        .userId(order.getUserId())
        .taskId(order.getTaskId())
        .items(mapItems(order.getItems()))
        .totalAmount(order.getTotalAmount())
        .status(order.getStatus())
        .shippingAddress(order.getShippingAddress())
        .notes(order.getNotes())
        .createdAt(order.getCreatedAt())
        .updatedAt(order.getUpdatedAt())
        .paidAt(order.getPaidAt())
        .shippedAt(order.getShippedAt())
        .deliveredAt(order.getDeliveredAt())
        .build();
  }

  private List<OrderItemResponse> mapItems(List<OrderItem> items) {
    if (items == null) {
      return List.of();
    }
    return items.stream().map(this::toItemResponse).collect(Collectors.toList());
  }

  private OrderItemResponse toItemResponse(OrderItem item) {
    if (item == null) {
      return null;
    }
    return OrderItemResponse.builder()
        .productId(item.getProductId())
        .productName(item.getProductName())
        .quantity(item.getQuantity())
        .price(item.getPrice())
        .subtotal(item.getSubtotal())
        .customizations(item.getCustomizations())
        .build();
  }
}
