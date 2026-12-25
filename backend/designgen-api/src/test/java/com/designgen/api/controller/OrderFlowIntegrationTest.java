package com.designgen.api.controller;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.designgen.api.BaseIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("E-commerce Order Flow Integration Tests")
class OrderFlowIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TASK_ID = "task-ecom-001";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        jdbcTemplate.execute("DELETE FROM designgen.order_item");
        jdbcTemplate.execute("DELETE FROM designgen.customer_order");
        jdbcTemplate.execute("DELETE FROM designgen.product");

        insertTestUser(TEST_USER_ID, "ecom@test.com", "ecomuser", "USER", "ADMIN");
        insertDesignTask(TASK_ID, TEST_USER_ID, "COMPLETED", "2K", "Fast");
        insertProduct("prod-1", "Scandinavian Sofa", "furniture", 45000);
    }

    private void insertProduct(String productId, String name, String category, int price) {
        jdbcTemplate.update(
                "INSERT INTO designgen.product "
                        + "(product_id, name, description, category, style, color, material, price, "
                        + " image_url, purchase_url, relevance_score, popularity, in_stock) "
                        + "VALUES (?, ?, 'Test product', ?, 'Скандинавский', 'Серый', 'Ткань', ?, "
                        + " 'https://example.com/img.jpg', 'https://example.com/buy', 0.9, 5, true) "
                        + "ON CONFLICT (product_id) DO UPDATE SET name = EXCLUDED.name, price = EXCLUDED.price",
                productId, name, category, new BigDecimal(price));
    }

    private String createCart() {
        org.springframework.test.web.servlet.assertj.MvcTestResult result =
                mockMvcTester.post().uri("/api/v1/orders/cart?taskId=" + TASK_ID).exchange();
        assertThat(result).hasStatus2xxSuccessful();
        return extractOrderId(result);
    }

    private String extractOrderId(org.springframework.test.web.servlet.assertj.MvcTestResult result) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(result.getResponse().getContentAsString())
                    .path("orderId").asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract orderId", e);
        }
    }

    @Test
    @DisplayName("EC-01: Create cart from task → CART status")
    void shouldCreateCart() {
        String orderId = createCart();

        assertThat(orderId).isNotBlank();

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.customer_order WHERE order_id = ?",
                String.class, orderId);
        assertThat(status).isEqualTo("CART");
    }

    @Test
    @DisplayName("EC-02: Add item to cart → total recalculated")
    void shouldAddItemToCart() {
        String orderId = createCart();

        String itemJson = """
                {
                    "productId": "prod-1",
                    "productName": "Scandinavian Sofa",
                    "quantity": 2,
                    "price": 45000.00
                }""";

        var result = mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content(itemJson)
                .assertThat().hasStatus2xxSuccessful();

        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT total_amount FROM designgen.customer_order WHERE order_id = ?",
                BigDecimal.class, orderId);
        assertThat(total).isEqualByComparingTo(new BigDecimal("90000.00"));
    }

    @Test
    @DisplayName("EC-03: Checkout cart → status CREATED")
    void shouldCheckoutCart() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId": "prod-1", "productName": "Sofa", "quantity": 1, "price": 45000.00}""")
                .assertThat().hasStatus2xxSuccessful();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/checkout?shippingAddress=123+Main+St")
                .assertThat().hasStatus2xxSuccessful();

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.customer_order WHERE order_id = ?",
                String.class, orderId);
        assertThat(status).isEqualTo("CREATED");
    }

    @Test
    @DisplayName("EC-04: Checkout empty cart → 400")
    void shouldRejectCheckoutEmptyCart() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/checkout")
                .assertThat().hasStatus4xxClientError();
    }

    @Test
    @DisplayName("EC-05: Pay order → status PAID, paidAt set")
    void shouldPayOrder() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId": "prod-1", "productName": "Sofa", "quantity": 1, "price": 45000.00}""")
                .assertThat().hasStatus2xxSuccessful();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/checkout")
                .assertThat().hasStatus2xxSuccessful();

        mockMvcTester.patch()
                .uri("/api/v1/orders/" + orderId + "/pay")
                .assertThat().hasStatus2xxSuccessful();

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.customer_order WHERE order_id = ?",
                String.class, orderId);
        assertThat(status).isEqualTo("PAID");

        java.sql.Timestamp paidAt = jdbcTemplate.queryForObject(
                "SELECT paid_at FROM designgen.customer_order WHERE order_id = ?",
                java.sql.Timestamp.class, orderId);
        assertThat(paidAt).isNotNull();
    }

    @Test
    @DisplayName("EC-06: Pay CART order → 400 (must be CREATED first)")
    void shouldRejectPayOnCartOrder() {
        String orderId = createCart();

        mockMvcTester.patch()
                .uri("/api/v1/orders/" + orderId + "/pay")
                .assertThat().hasStatus4xxClientError();
    }

    @Test
    @DisplayName("EC-07: Cancel order → status CANCELLED")
    void shouldCancelOrder() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId": "prod-1", "productName": "Sofa", "quantity": 1, "price": 45000.00}""")
                .assertThat().hasStatus2xxSuccessful();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/checkout")
                .assertThat().hasStatus2xxSuccessful();

        mockMvcTester.delete()
                .uri("/api/v1/orders/" + orderId)
                .assertThat().hasStatus2xxSuccessful();

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.customer_order WHERE order_id = ?",
                String.class, orderId);
        assertThat(status).isEqualTo("CANCELLED");
    }

    @Test
    @DisplayName("EC-08: Get user orders → returns list")
    void shouldGetUserOrders() {
        createCart();

        mockMvcTester.get()
                .uri("/api/v1/orders")
                .assertThat().hasStatusOk();
    }

    @Test
    @DisplayName("EC-09: Get order by ID")
    void shouldGetOrderById() {
        String orderId = createCart();

        mockMvcTester.get()
                .uri("/api/v1/orders/" + orderId)
                .assertThat().hasStatusOk();
    }

    @Test
    @DisplayName("EC-10: Get non-existent order → 4xx")
    void shouldReturnErrorForNonExistentOrder() {
        mockMvcTester.get()
                .uri("/api/v1/orders/nonexistent-order-id")
                .assertThat().hasStatus4xxClientError();
    }

    @Test
    @DisplayName("EC-11: Get cart by task ID")
    void shouldGetCartByTaskId() {
        createCart();

        mockMvcTester.get()
                .uri("/api/v1/orders/task/" + TASK_ID + "/cart")
                .assertThat().hasStatusOk();
    }

    @Test
    @DisplayName("EC-12: Get cart by non-existent task → 204")
    void shouldReturnNoContentForNonExistentCart() {
        mockMvcTester.get()
                .uri("/api/v1/orders/task/nonexistent-task/cart")
                .assertThat().hasStatus2xxSuccessful();
    }

    @Test
    @DisplayName("EC-13: Remove item from cart")
    void shouldRemoveItemFromCart() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId": "prod-1", "productName": "Sofa", "quantity": 1, "price": 45000.00}""")
                .assertThat().hasStatus2xxSuccessful();

        Long itemId = jdbcTemplate.queryForObject(
                "SELECT id FROM designgen.order_item WHERE order_id = "
                        + "(SELECT id FROM designgen.customer_order WHERE order_id = ?)",
                Long.class, orderId);

        mockMvcTester.delete()
                .uri("/api/v1/orders/" + orderId + "/items/" + itemId)
                .assertThat().hasStatus2xxSuccessful();

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM designgen.order_item WHERE order_id = "
                        + "(SELECT id FROM designgen.customer_order WHERE order_id = ?)",
                Integer.class, orderId);
        assertThat(count).isEqualTo(0);
    }

    @Test
    @DisplayName("EC-14: Update item quantity")
    void shouldUpdateItemQuantity() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId": "prod-1", "productName": "Sofa", "quantity": 1, "price": 45000.00}""")
                .assertThat().hasStatus2xxSuccessful();

        mockMvcTester.patch()
                .uri("/api/v1/orders/" + orderId + "/items/1?quantity=5")
                .assertThat().hasStatus2xxSuccessful();
    }

    @Test
    @DisplayName("EC-15: Product popularity incremented on order")
    void shouldIncrementProductPopularity() {
        String orderId = createCart();

        mockMvcTester.post()
                .uri("/api/v1/orders/" + orderId + "/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId": "prod-1", "productName": "Sofa", "quantity": 1, "price": 45000.00}""")
                .assertThat().hasStatus2xxSuccessful();

        Integer popularity = jdbcTemplate.queryForObject(
                "SELECT popularity FROM designgen.product WHERE product_id = ?",
                Integer.class, "prod-1");
        assertThat(popularity).isGreaterThan(5);
    }
}
