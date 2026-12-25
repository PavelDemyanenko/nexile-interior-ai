package com.designgen.application.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.Order;
import com.designgen.domain.model.OrderItem;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.OrderRepository;
import com.designgen.domain.repository.ProductRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    public static final String STATUS_CART = "CART";
    public static final String STATUS_CREATED = "CREATED";
    public static final String STATUS_PAID = "PAID";
    public static final String STATUS_PROCESSING = "PROCESSING";
    public static final String STATUS_SHIPPED = "SHIPPED";
    public static final String STATUS_DELIVERED = "DELIVERED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final DesignGeneratorService designGeneratorService;
    private final ObjectProvider<EmailService> emailServiceProvider;
    private final UserRepository userRepository;

    @Transactional
    public Order createOrder(String userId, String taskId, List<OrderItem> items,
                             String shippingAddress, String notes) {
        log.info("Creating order: userId={}, taskId={}", userId, taskId);

        Order order = Order.builder()
                .orderId(UUID.randomUUID().toString())
                .userId(userId)
                .taskId(taskId)
                .status(STATUS_CREATED)
                .shippingAddress(shippingAddress)
                .notes(notes)
                .build();

        if (items != null) {
            items.forEach(item -> {
                item.calculateSubtotal();
                order.addItem(item);
                incrementProductPopularity(item.getProductId());
            });
        }

        order.recalculateTotal();
        return orderRepository.save(order);
    }

    @Transactional
    public Order createCart(String userId, String taskId) {
        log.info("Creating cart: userId={}, taskId={}", userId, taskId);

        Order cart = Order.builder()
                .orderId(UUID.randomUUID().toString())
                .userId(userId)
                .taskId(taskId)
                .status(STATUS_CART)
                .build();
        return orderRepository.save(cart);
    }

    @Transactional
    public Order addItemToCart(String userId, String orderId, OrderItem item) {
        Order order = getOwnedOrder(userId, orderId);
        if (!STATUS_CART.equals(order.getStatus())) {
            throw new BusinessException("Can only add items to a cart", ErrorCodes.INVALID_INPUT);
        }
        item.calculateSubtotal();
        order.addItem(item);
        incrementProductPopularity(item.getProductId());
        return orderRepository.save(order);
    }

    @Transactional
    public Order removeItemFromCart(String userId, String orderId, Long itemId) {
        Order order = getOwnedOrder(userId, orderId);
        if (!STATUS_CART.equals(order.getStatus())) {
            throw new BusinessException("Can only remove items from a cart", ErrorCodes.INVALID_INPUT);
        }
        order.getItems().removeIf(item -> item.getId().equals(itemId));
        order.recalculateTotal();
        return orderRepository.save(order);
    }

    @Transactional
    public Order updateItemQuantity(String userId, String orderId, Long itemId, int quantity) {
        Order order = getOwnedOrder(userId, orderId);
        if (!STATUS_CART.equals(order.getStatus())) {
            throw new BusinessException("Can only update items in a cart", ErrorCodes.INVALID_INPUT);
        }
        if (quantity <= 0) {
            return removeItemFromCart(userId, orderId, itemId);
        }
        order.getItems().stream()
                .filter(item -> item.getId().equals(itemId))
                .findFirst()
                .ifPresent(item -> {
                    item.setQuantity(quantity);
                    item.calculateSubtotal();
                });
        order.recalculateTotal();
        return orderRepository.save(order);
    }

    @Transactional
    public Order checkout(String userId, String orderId, String shippingAddress, String notes) {
        Order order = getOwnedOrder(userId, orderId);
        if (!STATUS_CART.equals(order.getStatus())) {
            throw new BusinessException("Order is not a cart", ErrorCodes.INVALID_INPUT);
        }
        if (order.getItems().isEmpty()) {
            throw new BusinessException("Cannot checkout empty cart", ErrorCodes.INVALID_INPUT);
        }
        if (shippingAddress != null) {
            order.setShippingAddress(shippingAddress);
        }
        if (notes != null) {
            order.setNotes(notes);
        }
        order.recalculateTotal();
        order.setStatus(STATUS_CREATED);
        return orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public Order getOrder(String userId, String orderId) {
        return getOwnedOrder(userId, orderId);
    }

    @Transactional(readOnly = true)
    public List<Order> getUserOrders(String userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public Page<Order> getUserOrdersPaged(String userId, Pageable pageable) {
        return orderRepository.findByUserId(userId, pageable);
    }

    @Transactional
    public Order payOrder(String userId, String orderId) {
        Order order = getOwnedOrder(userId, orderId);
        if (!STATUS_CREATED.equals(order.getStatus())) {
            throw new BusinessException("Order must be in CREATED status to pay", ErrorCodes.INVALID_INPUT);
        }
        order.markAsPaid();
        Order saved = orderRepository.save(order);
        sendOrderConfirmedEmail(userId, saved);
        return saved;
    }

    @Transactional
    public Order cancelOrder(String userId, String orderId) {
        Order order = getOwnedOrder(userId, orderId);
        if (STATUS_DELIVERED.equals(order.getStatus()) || STATUS_SHIPPED.equals(order.getStatus())) {
            throw new BusinessException("Cannot cancel shipped/delivered order", ErrorCodes.INVALID_INPUT);
        }
        order.cancel();
        return orderRepository.save(order);
    }

    @Transactional
    public Order updateOrderStatus(String orderId, String status) {
        Order order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new BusinessException("Order not found: " + orderId, ErrorCodes.ORDER_NOT_FOUND));
        order.setStatus(status);
        return orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public Order getCartByTaskId(String userId, String taskId) {
        return orderRepository.findByTaskId(taskId)
                .filter(order -> order.getUserId().equals(userId))
                .filter(order -> STATUS_CART.equals(order.getStatus()))
                .orElse(null);
    }

    @Transactional
    public Order createOrderFromTask(String userId, String taskId, String shippingAddress, String notes) {
        log.info("Creating order from task: userId={}, taskId={}", userId, taskId);

        DesignState state = designGeneratorService.getTaskStatus(taskId);
        if (!userId.equals(state.getUserId())) {
            throw new BusinessException("Task does not belong to user", ErrorCodes.AUTHORIZATION_FAILED);
        }

        List<Object> rawProducts = state.getProducts();
        if (rawProducts == null || rawProducts.isEmpty()) {
            throw new BusinessException("No suggested products found for task", ErrorCodes.INVALID_INPUT);
        }

        List<OrderItem> items = new ArrayList<>();
        for (Object raw : rawProducts) {
            if (raw instanceof Map<?, ?> productMap) {
                String productId = (String) productMap.get("productId");
                if (productId == null) continue;
                String name = productMap.get("name") instanceof String s ? s : productId;
                Object priceObj = productMap.get("price");
                BigDecimal price = priceObj instanceof Number
                        ? BigDecimal.valueOf(((Number) priceObj).doubleValue())
                        : BigDecimal.ZERO;
                OrderItem item = OrderItem.builder()
                        .productId(productId)
                        .productName(name)
                        .quantity(1)
                        .price(price)
                        .build();
                item.calculateSubtotal();
                items.add(item);
            }
        }

        if (items.isEmpty()) {
            throw new BusinessException("No valid products with productId found", ErrorCodes.INVALID_INPUT);
        }

        return createOrder(userId, taskId, items, shippingAddress, notes);
    }

    private Order getOwnedOrder(String userId, String orderId) {
        Order order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new BusinessException("Order not found: " + orderId, ErrorCodes.ORDER_NOT_FOUND));
        if (!order.getUserId().equals(userId)) {
            throw new BusinessException("Order does not belong to user", ErrorCodes.AUTHORIZATION_FAILED);
        }
        return order;
    }

    private void incrementProductPopularity(String productId) {
        productRepository.findByProductId(productId)
                .ifPresent(product -> {
                    product.incrementPopularity();
                    productRepository.save(product);
                });
    }

    private void sendOrderConfirmedEmail(String userId, Order order) {
        EmailService emailService = emailServiceProvider.getIfAvailable();
        if (emailService == null) {
            return;
        }
        try {
            User user = userRepository.findByUserId(userId).orElse(null);
            if (user == null || user.getEmail() == null) {
                return;
            }
            String totalAmount = order.getTotalAmount() != null
                    ? order.getTotalAmount().toPlainString() + " ₽"
                    : "—";
            String itemsSummary = order.getItems().stream()
                    .map(item -> "• " + item.getProductName() + " ×" + item.getQuantity()
                            + " — " + item.getSubtotal().toPlainString() + " ₽")
                    .collect(Collectors.joining("\n"));
            emailService.sendOrderConfirmedEmail(
                    user.getEmail(),
                    order.getOrderId(),
                    totalAmount,
                    itemsSummary);
            log.info("Order confirmed email sent: orderId={}, to={}", order.getOrderId(), user.getEmail());
        } catch (Exception e) {
            log.warn("Failed to send order confirmed email for order: {}", order.getOrderId(), e);
        }
    }
}
