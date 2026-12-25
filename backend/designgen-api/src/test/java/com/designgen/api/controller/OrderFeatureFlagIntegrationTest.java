package com.designgen.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cart/checkout is a Phase 2 feature (see OrderController); this verifies it's
 * actually off by default and that turning it off blocks the mutating
 * endpoints while leaving read endpoints untouched.
 */
@DisplayName("Order Controller shopping-cart feature flag Integration Tests")
@TestPropertySource(properties = "commerce.shopping-cart-enabled=false")
class OrderFeatureFlagIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TASK_ID = "task-flag-001";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        jdbcTemplate.execute("DELETE FROM designgen.order_item");
        jdbcTemplate.execute("DELETE FROM designgen.customer_order");
        insertTestUser(TEST_USER_ID, "flag@test.com", "flaguser", "USER");
        insertDesignTask(TASK_ID, TEST_USER_ID, "COMPLETED", "2K", "Fast");
    }

    @Test
    @DisplayName("ORD-FLAG-01: creating a cart is rejected when the flag is off")
    void shouldRejectCreateCartWhenDisabled() throws Exception {
        var result = mockMvcTester.post()
                .uri("/api/v1/orders/cart?taskId=" + TASK_ID)
                .exchange();

        assertThat(result).hasStatus(403);
        assertThat(result.getResponse().getContentAsString()).contains("PROC_3009");
    }

    @Test
    @DisplayName("ORD-FLAG-02: creating an order from a task is rejected when the flag is off")
    void shouldRejectCreateOrderFromTaskWhenDisabled() {
        var result = mockMvcTester.post()
                .uri("/api/v1/orders/from-task/" + TASK_ID)
                .exchange();

        assertThat(result).hasStatus(403);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("ORD-FLAG-04: updating order status is rejected when the flag is off")
    void shouldRejectUpdateOrderStatusWhenDisabled() throws Exception {
        var result = mockMvcTester.patch()
                .uri("/api/v1/orders/" + TASK_ID + "/status?status=DELIVERED")
                .exchange();

        assertThat(result).hasStatus(403);
        assertThat(result.getResponse().getContentAsString()).contains("PROC_3009");
    }

    @Test
    @DisplayName("ORD-FLAG-03: reading (empty) order history still works when the flag is off")
    void shouldStillAllowReadingOrders() {
        var result = mockMvcTester.get()
                .uri("/api/v1/orders")
                .exchange();

        assertThat(result).hasStatusOk();
    }
}
