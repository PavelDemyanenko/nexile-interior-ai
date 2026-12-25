package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.Order;
import com.designgen.domain.model.OrderItem;
import com.designgen.domain.model.Product;
import com.designgen.domain.repository.OrderRepository;
import com.designgen.domain.repository.ProductRepository;
import com.designgen.domain.repository.UserRepository;
import com.designgen.infrastructure.mail.EmailService;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderService unit tests")
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private DesignGeneratorService designGeneratorService;
    @Mock
    private ObjectProvider<EmailService> emailServiceProvider;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderService orderService;

    private static final String USER_ID = "user-1";
    private static final String OTHER_USER_ID = "user-2";
    private static final String TASK_ID = "task-1";
    private static final String ORDER_ID = "order-1";

    private OrderItem buildItem(String productId, String name, int qty, BigDecimal price) {
        OrderItem item = OrderItem.builder()
                .productId(productId)
                .productName(name)
                .quantity(qty)
                .price(price)
                .build();
        item.calculateSubtotal();
        return item;
    }

    private Order buildOrder(String orderId, String userId, String status) {
        return Order.builder()
                .orderId(orderId)
                .userId(userId)
                .taskId(TASK_ID)
                .status(status)
                .build();
    }

    @Nested
    @DisplayName("createOrder")
    class CreateOrder {

        @Test
        @DisplayName("should create order with items and calculate total")
        void shouldCreateOrderWithItems() {
            OrderItem item1 = buildItem("prod-1", "Sofa", 1, new BigDecimal("50000"));
            OrderItem item2 = buildItem("prod-2", "Chair", 2, new BigDecimal("12000"));

            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrder(USER_ID, TASK_ID,
                    List.of(item1, item2), "123 Main St", "urgent");

            assertThat(result.getStatus()).isEqualTo("CREATED");
            assertThat(result.getShippingAddress()).isEqualTo("123 Main St");
            assertThat(result.getNotes()).isEqualTo("urgent");
            assertThat(result.getItems()).hasSize(2);
            assertThat(result.getTotalAmount()).isEqualByComparingTo(new BigDecimal("74000"));
            verify(productRepository).findByProductId("prod-1");
            verify(productRepository).findByProductId("prod-2");
        }

        @Test
        @DisplayName("should create order with null items list")
        void shouldCreateOrderWithNullItems() {
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrder(USER_ID, TASK_ID, null, null, null);

            assertThat(result.getStatus()).isEqualTo("CREATED");
            assertThat(result.getItems()).isEmpty();
            assertThat(result.getTotalAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Nested
    @DisplayName("createCart")
    class CreateCart {

        @Test
        @DisplayName("should create cart with CART status")
        void shouldCreateCart() {
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createCart(USER_ID, TASK_ID);

            assertThat(result.getStatus()).isEqualTo("CART");
            assertThat(result.getUserId()).isEqualTo(USER_ID);
            assertThat(result.getTaskId()).isEqualTo(TASK_ID);
        }
    }

    @Nested
    @DisplayName("addItemToCart")
    class AddItemToCart {

        @Test
        @DisplayName("should add item to cart and recalculate total")
        void shouldAddItemToCart() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(cart));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            OrderItem item = buildItem("prod-1", "Lamp", 1, new BigDecimal("5000"));
            Order result = orderService.addItemToCart(USER_ID, ORDER_ID, item);

            assertThat(result.getItems()).hasSize(1);
            assertThat(result.getTotalAmount()).isEqualByComparingTo(new BigDecimal("5000"));
            verify(productRepository).findByProductId("prod-1");
        }

        @Test
        @DisplayName("should reject adding to non-CART order")
        void shouldRejectAddToNonCartOrder() {
            Order order = buildOrder(ORDER_ID, USER_ID, "CREATED");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            OrderItem item = buildItem("prod-1", "Lamp", 1, new BigDecimal("5000"));

            assertThatThrownBy(() -> orderService.addItemToCart(USER_ID, ORDER_ID, item))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Can only add items to a cart");
            verify(orderRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("removeItemFromCart")
    class RemoveItemFromCart {

        @Test
        @DisplayName("should remove item from cart")
        void shouldRemoveItem() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            OrderItem item = buildItem("prod-1", "Lamp", 1, new BigDecimal("5000"));
            item.setId(10L);
            cart.addItem(item);
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(cart));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.removeItemFromCart(USER_ID, ORDER_ID, 10L);

            assertThat(result.getItems()).isEmpty();
        }

        @Test
        @DisplayName("should reject removing from non-CART order")
        void shouldRejectRemoveFromNonCart() {
            Order order = buildOrder(ORDER_ID, USER_ID, "PAID");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.removeItemFromCart(USER_ID, ORDER_ID, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Can only remove items from a cart");
        }
    }

    @Nested
    @DisplayName("updateItemQuantity")
    class UpdateItemQuantity {

        @Test
        @DisplayName("should update quantity and recalculate subtotal")
        void shouldUpdateQuantity() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            OrderItem item = buildItem("prod-1", "Lamp", 1, new BigDecimal("5000"));
            item.setId(10L);
            cart.addItem(item);
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(cart));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.updateItemQuantity(USER_ID, ORDER_ID, 10L, 3);

            OrderItem updated = result.getItems().get(0);
            assertThat(updated.getQuantity()).isEqualTo(3);
            assertThat(updated.getSubtotal()).isEqualByComparingTo(new BigDecimal("15000"));
            assertThat(result.getTotalAmount()).isEqualByComparingTo(new BigDecimal("15000"));
        }

        @Test
        @DisplayName("quantity <= 0 should remove item")
        void shouldRemoveItemWhenQuantityZero() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            OrderItem item = buildItem("prod-1", "Lamp", 1, new BigDecimal("5000"));
            item.setId(10L);
            cart.addItem(item);
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(cart));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.updateItemQuantity(USER_ID, ORDER_ID, 10L, 0);

            assertThat(result.getItems()).isEmpty();
        }

        @Test
        @DisplayName("should reject update on non-CART order")
        void shouldRejectUpdateOnNonCart() {
            Order order = buildOrder(ORDER_ID, USER_ID, "PAID");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.updateItemQuantity(USER_ID, ORDER_ID, 1L, 5))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Can only update items in a cart");
        }
    }

    @Nested
    @DisplayName("checkout")
    class Checkout {

        @Test
        @DisplayName("should checkout cart with items")
        void shouldCheckoutCart() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            cart.addItem(buildItem("prod-1", "Lamp", 1, new BigDecimal("5000")));
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(cart));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.checkout(USER_ID, ORDER_ID, "456 Oak Ave", "gift wrap");

            assertThat(result.getStatus()).isEqualTo("CREATED");
            assertThat(result.getShippingAddress()).isEqualTo("456 Oak Ave");
            assertThat(result.getNotes()).isEqualTo("gift wrap");
        }

        @Test
        @DisplayName("should reject checkout of empty cart")
        void shouldRejectEmptyCartCheckout() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(cart));

            assertThatThrownBy(() -> orderService.checkout(USER_ID, ORDER_ID, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Cannot checkout empty cart");
        }

        @Test
        @DisplayName("should reject checkout of non-CART order")
        void shouldRejectCheckoutNonCart() {
            Order order = buildOrder(ORDER_ID, USER_ID, "PAID");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.checkout(USER_ID, ORDER_ID, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Order is not a cart");
        }
    }

    @Nested
    @DisplayName("payOrder")
    class PayOrder {

        @Test
        @DisplayName("should pay CREATED order")
        void shouldPayCreatedOrder() {
            Order order = buildOrder(ORDER_ID, USER_ID, "CREATED");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.payOrder(USER_ID, ORDER_ID);

            assertThat(result.getStatus()).isEqualTo("PAID");
            assertThat(result.getPaidAt()).isNotNull();
        }

        @Test
        @DisplayName("should reject paying non-CREATED order")
        void shouldRejectPayingNonCreatedOrder() {
            Order order = buildOrder(ORDER_ID, USER_ID, "CART");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.payOrder(USER_ID, ORDER_ID))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Order must be in CREATED status to pay");
        }
    }

    @Nested
    @DisplayName("cancelOrder")
    class CancelOrder {

        @Test
        @DisplayName("should cancel order in CREATED status")
        void shouldCancelCreatedOrder() {
            Order order = buildOrder(ORDER_ID, USER_ID, "CREATED");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.cancelOrder(USER_ID, ORDER_ID);

            assertThat(result.getStatus()).isEqualTo("CANCELLED");
        }

        @Test
        @DisplayName("should reject cancelling DELIVERED order")
        void shouldRejectCancelDelivered() {
            Order order = buildOrder(ORDER_ID, USER_ID, "DELIVERED");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.cancelOrder(USER_ID, ORDER_ID))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Cannot cancel shipped/delivered order");
        }

        @Test
        @DisplayName("should reject cancelling SHIPPED order")
        void shouldRejectCancelShipped() {
            Order order = buildOrder(ORDER_ID, USER_ID, "SHIPPED");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.cancelOrder(USER_ID, ORDER_ID))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Cannot cancel shipped/delivered order");
        }
    }

    @Nested
    @DisplayName("ownership checks")
    class OwnershipChecks {

        @Test
        @DisplayName("should reject access to order owned by another user")
        void shouldRejectAccessToOtherUsersOrder() {
            Order order = buildOrder(ORDER_ID, OTHER_USER_ID, "CART");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));

            assertThatThrownBy(() -> orderService.getOrder(USER_ID, ORDER_ID))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Order does not belong to user")
                    .extracting("code").isEqualTo(ErrorCodes.AUTHORIZATION_FAILED);
        }

        @Test
        @DisplayName("should throw ORDER_NOT_FOUND when order does not exist")
        void shouldThrowWhenOrderNotFound() {
            when(orderRepository.findByOrderId("nonexistent")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.getOrder(USER_ID, "nonexistent"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Order not found")
                    .extracting("code").isEqualTo(ErrorCodes.ORDER_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("createOrderFromTask — product-map parsing")
    class CreateOrderFromTask {

        private DesignState buildStateWithProducts(String userId, List<Object> products) {
            DesignState state = DesignState.initial("task-1", userId, "/test.jpg");
            state.getData().put("products", products);
            return state;
        }

        @Test
        @DisplayName("should create order from valid products in DesignState")
        void shouldCreateOrderFromTaskWithValidProducts() {
            List<Object> products = List.of(
                    Map.of("productId", "prod-1", "name", "Sofa", "price", 50000),
                    Map.of("productId", "prod-2", "name", "Chair", "price", 12000.5));
            DesignState state = buildStateWithProducts(USER_ID, products);

            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrderFromTask(USER_ID, TASK_ID, "123 Main St", null);

            assertThat(result.getStatus()).isEqualTo("CREATED");
            assertThat(result.getItems()).hasSize(2);
            assertThat(result.getItems().get(0).getProductId()).isEqualTo("prod-1");
            assertThat(result.getItems().get(0).getProductName()).isEqualTo("Sofa");
            assertThat(result.getItems().get(0).getPrice()).isEqualByComparingTo(new BigDecimal("50000"));
            assertThat(result.getItems().get(1).getPrice())
                    .isEqualByComparingTo(new BigDecimal("12000.5"));
        }

        @Test
        @DisplayName("should reject when task belongs to another user")
        void shouldRejectWhenTaskBelongsToOtherUser() {
            DesignState state = buildStateWithProducts(OTHER_USER_ID, List.of());
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);

            assertThatThrownBy(() -> orderService.createOrderFromTask(USER_ID, TASK_ID, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Task does not belong to user")
                    .extracting("code").isEqualTo(ErrorCodes.AUTHORIZATION_FAILED);
        }

        @Test
        @DisplayName("should reject when no products in DesignState")
        void shouldRejectWhenNoProducts() {
            DesignState state = buildStateWithProducts(USER_ID, List.of());
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);

            assertThatThrownBy(() -> orderService.createOrderFromTask(USER_ID, TASK_ID, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("No suggested products");
        }

        @Test
        @DisplayName("should reject when all products have null productId")
        void shouldRejectWhenAllProductsLackProductId() {
            List<Object> products = List.of(
                    Map.of("name", "No-ID-Product", "price", 100),
                    Map.of("name", "Another-No-ID", "price", 200));
            DesignState state = buildStateWithProducts(USER_ID, products);
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);

            assertThatThrownBy(() -> orderService.createOrderFromTask(USER_ID, TASK_ID, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("No valid products with productId");
        }

        @Test
        @DisplayName("should skip products with null productId but keep valid ones")
        void shouldSkipProductsWithNullProductId() {
            List<Object> products = List.of(
                    Map.of("name", "No-ID", "price", 100),
                    Map.of("productId", "prod-1", "name", "Valid Product", "price", 500));
            DesignState state = buildStateWithProducts(USER_ID, products);
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrderFromTask(USER_ID, TASK_ID, null, null);

            assertThat(result.getItems()).hasSize(1);
            assertThat(result.getItems().get(0).getProductId()).isEqualTo("prod-1");
        }

        @Test
        @DisplayName("should default price to ZERO when price is not a Number")
        void shouldDefaultPriceToZeroWhenNotNumber() {
            List<Object> products = List.of(
                    Map.of("productId", "prod-1", "name", "String-Price", "price", "not-a-number"));
            DesignState state = buildStateWithProducts(USER_ID, products);
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrderFromTask(USER_ID, TASK_ID, null, null);

            assertThat(result.getItems().get(0).getPrice()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        @DisplayName("should use productId as name when name is missing or non-String")
        void shouldUseProductIdAsNameWhenNameMissing() {
            List<Object> products = List.of(
                    Map.of("productId", "prod-1", "price", 100));
            DesignState state = buildStateWithProducts(USER_ID, products);
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrderFromTask(USER_ID, TASK_ID, null, null);

            assertThat(result.getItems().get(0).getProductName()).isEqualTo("prod-1");
        }

        @Test
        @DisplayName("should handle Integer price correctly")
        void shouldHandleIntegerPrice() {
            List<Object> products = List.of(
                    Map.of("productId", "prod-1", "name", "Test", "price", 999));
            DesignState state = buildStateWithProducts(USER_ID, products);
            when(designGeneratorService.getTaskStatus(TASK_ID)).thenReturn(state);
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.createOrderFromTask(USER_ID, TASK_ID, null, null);

            assertThat(result.getItems().get(0).getPrice()).isEqualByComparingTo(new BigDecimal("999.0"));
        }
    }

    @Nested
    @DisplayName("getCartByTaskId")
    class GetCartByTaskId {

        @Test
        @DisplayName("should return cart for task owned by user")
        void shouldReturnCartForUser() {
            Order cart = buildOrder(ORDER_ID, USER_ID, "CART");
            when(orderRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(cart));

            Order result = orderService.getCartByTaskId(USER_ID, TASK_ID);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo("CART");
        }

        @Test
        @DisplayName("should return null when cart belongs to another user")
        void shouldReturnNullForOtherUserCart() {
            Order cart = buildOrder(ORDER_ID, OTHER_USER_ID, "CART");
            when(orderRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(cart));

            Order result = orderService.getCartByTaskId(USER_ID, TASK_ID);

            assertThat(result).isNull();
        }

        @Test
        @DisplayName("should return null when task has non-CART order")
        void shouldReturnNullForNonCartOrder() {
            Order order = buildOrder(ORDER_ID, USER_ID, "PAID");
            when(orderRepository.findByTaskId(TASK_ID)).thenReturn(Optional.of(order));

            Order result = orderService.getCartByTaskId(USER_ID, TASK_ID);

            assertThat(result).isNull();
        }

        @Test
        @DisplayName("should return null when no order exists for task")
        void shouldReturnNullWhenNoOrder() {
            when(orderRepository.findByTaskId(TASK_ID)).thenReturn(Optional.empty());

            Order result = orderService.getCartByTaskId(USER_ID, TASK_ID);

            assertThat(result).isNull();
        }
    }

    @Nested
    @DisplayName("updateOrderStatus")
    class UpdateOrderStatus {

        @Test
        @DisplayName("should update status for existing order")
        void shouldUpdateStatus() {
            Order order = buildOrder(ORDER_ID, USER_ID, "CREATED");
            when(orderRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(order));
            when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.updateOrderStatus(ORDER_ID, "PROCESSING");

            assertThat(result.getStatus()).isEqualTo("PROCESSING");
        }

        @Test
        @DisplayName("should throw ORDER_NOT_FOUND for nonexistent order")
        void shouldThrowForNonexistentOrder() {
            when(orderRepository.findByOrderId("nonexistent")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.updateOrderStatus("nonexistent", "PAID"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("code").isEqualTo(ErrorCodes.ORDER_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("incrementProductPopularity: should increment when product found")
    void shouldIncrementProductPopularity() {
        Product product = Product.builder()
                .productId("prod-1")
                .name("Test")
                .price(new BigDecimal("100"))
                .popularity(5)
                .build();
        when(productRepository.findByProductId("prod-1")).thenReturn(Optional.of(product));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderItem item = buildItem("prod-1", "Test", 1, new BigDecimal("100"));
        orderService.createOrder(USER_ID, TASK_ID, List.of(item), null, null);

        assertThat(product.getPopularity()).isEqualTo(6);
        verify(productRepository).save(product);
    }
}
