package com.designgen.api.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.designgen.api.dto.request.OrderItemRequest;
import com.designgen.api.dto.request.OrderRequest;
import com.designgen.api.dto.response.OrderResponse;
import com.designgen.api.mapper.OrderMapper;
import com.designgen.application.service.OrderService;
import com.designgen.domain.model.Order;
import com.designgen.domain.model.OrderItem;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Native cart/checkout is the Phase 2 commercial model (see design_summary.md):
 * Phase 1 ships with the email lead-gen flow only and this API disabled by
 * default, mirroring the mobile client's {@code FeatureFlags.SHOPPING_CART_ENABLED}.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final OrderMapper orderMapper;
    private final CurrentUserProvider currentUserProvider;

    @Value("${commerce.shopping-cart-enabled:false}")
    private boolean shoppingCartEnabled;

    private void requireShoppingCartEnabled() {
        if (!shoppingCartEnabled) {
            throw new BusinessException("Shopping cart is not available yet", ErrorCodes.FEATURE_DISABLED);
        }
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody OrderRequest request) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        log.info("Create order: userId={}, taskId={}", userId, request.getTaskId());

        List<OrderItem> items = request.getItems().stream()
                .map(this::toOrderItem).toList();

        Order order = orderService.createOrder(
                userId, request.getTaskId(), items, request.getShippingAddress(), request.getNotes());
        return ResponseEntity.status(HttpStatus.CREATED).body(orderMapper.toResponse(order));
    }

    @PostMapping("/cart")
    public ResponseEntity<OrderResponse> createCart(@RequestParam String taskId) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        log.info("Create cart: userId={}, taskId={}", userId, taskId);
        Order cart = orderService.createCart(userId, taskId);
        return ResponseEntity.status(HttpStatus.CREATED).body(orderMapper.toResponse(cart));
    }

    @PostMapping("/{orderId}/items")
    public ResponseEntity<OrderResponse> addItem(
            @PathVariable String orderId, @Valid @RequestBody OrderItemRequest itemRequest) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        OrderItem item = toOrderItem(itemRequest);
        Order order = orderService.addItemToCart(userId, orderId, item);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @DeleteMapping("/{orderId}/items/{itemId}")
    public ResponseEntity<OrderResponse> removeItem(
            @PathVariable String orderId, @PathVariable Long itemId) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        Order order = orderService.removeItemFromCart(userId, orderId, itemId);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @PatchMapping("/{orderId}/items/{itemId}")
    public ResponseEntity<OrderResponse> updateItemQuantity(
            @PathVariable String orderId, @PathVariable Long itemId, @RequestParam int quantity) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        Order order = orderService.updateItemQuantity(userId, orderId, itemId, quantity);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @PostMapping("/{orderId}/checkout")
    public ResponseEntity<OrderResponse> checkout(
            @PathVariable String orderId,
            @RequestParam(required = false) String shippingAddress,
            @RequestParam(required = false) String notes) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        Order order = orderService.checkout(userId, orderId, shippingAddress, notes);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @GetMapping
    public ResponseEntity<List<OrderResponse>> getUserOrders() {
        String userId = currentUserProvider.getCurrentUserId();
        List<Order> orders = orderService.getUserOrders(userId);
        List<OrderResponse> responses = orders.stream()
                .map(orderMapper::toResponse).toList();
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable String orderId) {
        String userId = currentUserProvider.getCurrentUserId();
        Order order = orderService.getOrder(userId, orderId);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @GetMapping("/task/{taskId}/cart")
    public ResponseEntity<OrderResponse> getCartByTaskId(@PathVariable String taskId) {
        String userId = currentUserProvider.getCurrentUserId();
        Order cart = orderService.getCartByTaskId(userId, taskId);
        if (cart == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(orderMapper.toResponse(cart));
    }

    @PatchMapping("/{orderId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrderResponse> updateOrderStatus(
            @PathVariable String orderId, @RequestParam String status) {
        requireShoppingCartEnabled();
        Order order = orderService.updateOrderStatus(orderId, status);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @PatchMapping("/{orderId}/pay")
    public ResponseEntity<OrderResponse> payOrder(@PathVariable String orderId) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        Order order = orderService.payOrder(userId, orderId);
        return ResponseEntity.ok(orderMapper.toResponse(order));
    }

    @PostMapping("/from-task/{taskId}")
    public ResponseEntity<OrderResponse> createOrderFromTask(
            @PathVariable String taskId,
            @RequestParam(required = false) String shippingAddress,
            @RequestParam(required = false) String notes) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        log.info("Create order from task: userId={}, taskId={}", userId, taskId);
        Order order = orderService.createOrderFromTask(userId, taskId, shippingAddress, notes);
        return ResponseEntity.status(HttpStatus.CREATED).body(orderMapper.toResponse(order));
    }

    @DeleteMapping("/{orderId}")
    public ResponseEntity<Void> cancelOrder(@PathVariable String orderId) {
        requireShoppingCartEnabled();
        String userId = currentUserProvider.getCurrentUserId();
        orderService.cancelOrder(userId, orderId);
        return ResponseEntity.noContent().build();
    }

    private OrderItem toOrderItem(OrderItemRequest request) {
        OrderItem item = OrderItem.builder()
                .productId(request.getProductId())
                .productName(request.getProductName())
                .quantity(request.getQuantity())
                .price(request.getPrice())
                .customizations(request.getCustomizations())
                .build();
        item.calculateSubtotal();
        return item;
    }
}
