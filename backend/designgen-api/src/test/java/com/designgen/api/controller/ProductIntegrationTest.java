package com.designgen.api.controller;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.application.service.IdempotencyService;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Product Controller Integration Tests")
class ProductIntegrationTest extends BaseIntegrationTest {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        jdbcTemplate.execute("DELETE FROM designgen.product");
        insertProducts();
    }

    private void insertProducts() {
        insertProduct("prod-001", "Scandinavian Sofa", "Уютный диван в скандинавском стиле",
                "furniture", "Scandinavian", "Grey", "Fabric", 45000, 10, 0.95, true);
        insertProduct("prod-002", "Modern Table", "Стол в современном стиле",
                "furniture", "Modern", "White", "Wood", 25000, 8, 0.88, true);
        insertProduct("prod-003", "Classic Chair", "Классическое кресло",
                "furniture", "Classic", "Brown", "Leather", 35000, 5, 0.80, true);
        insertProduct("prod-004", "Industrial Lamp", "Лампа в индустриальном стиле",
                "lighting", "Industrial", "Black", "Metal", 8000, 20, 0.92, true);
        insertProduct("prod-005", "Out of Stock Rug", "Коверт нет в наличии",
                "textiles", "Scandinavian", "Beige", "Wool", 15000, 3, 0.70, false);
    }

    private void insertProduct(String productId, String name, String description,
                               String category, String style, String color, String material,
                               int price, int popularity, double relevance, boolean inStock) {
        jdbcTemplate.update(
                "INSERT INTO designgen.product "
                        + "(product_id, name, description, category, style, color, material, price, "
                        + " image_url, purchase_url, relevance_score, popularity, in_stock) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'https://example.com/img.jpg', "
                        + " 'https://example.com/buy', ?, ?, ?) "
                        + "ON CONFLICT (product_id) DO UPDATE SET name = EXCLUDED.name, "
                        + " description = EXCLUDED.description, category = EXCLUDED.category, "
                        + " style = EXCLUDED.style, color = EXCLUDED.color, material = EXCLUDED.material, "
                        + " price = EXCLUDED.price, popularity = EXCLUDED.popularity, "
                        + " relevance_score = EXCLUDED.relevance_score, in_stock = EXCLUDED.in_stock",
                productId, name, description, category, style, color, material,
                new BigDecimal(price), relevance, popularity, inStock);
    }

    private String body(org.springframework.test.web.servlet.assertj.MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products")
    class GetAllProducts {

        @Test
        @DisplayName("PROD-01: Get all products paginated → 200")
        void shouldReturnPaginatedProducts() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products?page=0&size=10")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("prod-001");
            assertThat(responseBody).contains("prod-002");
        }

        @Test
        @DisplayName("PROD-02: Pagination returns correct page size")
        void shouldRespectPageSize() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products?page=0&size=2")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("\"totalElements\":5");
            assertThat(responseBody).contains("\"totalPages\":3");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products/{productId}")
    class GetProductById {

        @Test
        @DisplayName("PROD-03: Get product by productId → 200")
        void shouldReturnProductByProductId() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/prod-001")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).contains("prod-001");
        }

        @Test
        @DisplayName("PROD-04: Get non-existent product → 404")
        void shouldReturn404ForNonExistentProduct() {
            mockMvcTester.get()
                    .uri("/api/v1/products/non-existent")
                    .assertThat().hasStatus4xxClientError();
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products/search")
    class SearchProducts {

        @Test
        @DisplayName("PROD-05: Search by keyword in name → 200 + matching results")
        void shouldSearchByName() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/search?keyword=Scandinavian")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
        }

        @Test
        @DisplayName("PROD-06: Search by keyword in category → 200 + matching results")
        void shouldSearchByCategory() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/search?keyword=furniture")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).contains("Modern Table");
            assertThat(responseBody).contains("Classic Chair");
        }

        @Test
        @DisplayName("PROD-07: Search with no matches → 200 + empty list")
        void shouldReturnEmptyForNoMatches() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/search?keyword=zzznomatchzzz")
                    .exchange();

            assertThat(result).hasStatusOk();
            assertThat(body(result)).contains("[]");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products/category/{category}")
    class GetByCategory {

        @Test
        @DisplayName("PROD-08: Get products by category → 200 + in-stock only")
        void shouldReturnProductsByCategory() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/category/furniture")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).contains("Modern Table");
            assertThat(responseBody).contains("Classic Chair");
        }

        @Test
        @DisplayName("PROD-09: Get products by non-existent category → 200 + empty")
        void shouldReturnEmptyForNonExistentCategory() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/category/zzz")
                    .exchange();

            assertThat(result).hasStatusOk();
            assertThat(body(result)).contains("[]");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products/style/{style}")
    class GetByStyle {

        @Test
        @DisplayName("PROD-10: Get products by style → 200 + in-stock only")
        void shouldReturnProductsByStyle() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/style/Scandinavian")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).doesNotContain("Out of Stock Rug");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products/popular")
    class GetPopular {

        @Test
        @DisplayName("PROD-11: Get popular products → 200 + ordered by popularity DESC")
        void shouldReturnPopularProducts() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/popular?size=3")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Industrial Lamp");
            assertThat(responseBody).contains("Scandinavian Sofa");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/products/filter")
    class FilterProducts {

        @Test
        @DisplayName("PROD-12: Filter by category and style → 200 + matching results")
        void shouldFilterByCategoryAndStyle() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/filter?category=furniture&style=Scandinavian")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).doesNotContain("Industrial Lamp");
        }

        @Test
        @DisplayName("PROD-13: Filter by price range → 200 + matching results")
        void shouldFilterByPriceRange() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/filter?minPrice=20000&maxPrice=50000")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).contains("Modern Table");
            assertThat(responseBody).contains("Classic Chair");
            assertThat(responseBody).doesNotContain("Industrial Lamp");
        }

        @Test
        @DisplayName("PROD-14: Filter by color → 200 + matching results")
        void shouldFilterByColor() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/filter?color=Grey")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
        }

        @Test
        @DisplayName("PROD-15: Filter excludes out-of-stock products → 200 + in-stock only")
        void shouldExcludeOutOfStock() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/filter?style=Scandinavian")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).doesNotContain("Out of Stock Rug");
        }

        @Test
        @DisplayName("PROD-16: Filter with no params → 200 + all in-stock products")
        void shouldReturnAllInStockWhenNoParams() {
            var result = mockMvcTester.get()
                    .uri("/api/v1/products/filter")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("Scandinavian Sofa");
            assertThat(responseBody).contains("Industrial Lamp");
            assertThat(responseBody).doesNotContain("Out of Stock Rug");
        }
    }

    @Nested
    @DisplayName("POST /api/v1/products/send-list")
    class SendProductList {

        private static final String CURRENT_USER_ID = "test-user-1";

        @Test
        @DisplayName("PROD-23: send-list with a malformed email → 400, rejected before any ownership check")
        void shouldRejectMalformedEmail() {
            var result = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-does-not-matter\", \"email\": \"not-an-email\"}")
                    .exchange();

            assertThat(result).hasStatus(400);
        }

        @Test
        @DisplayName("PROD-17: send-list for a task owned by another user → 403")
        void shouldRejectSendListForNonOwnedTask() {
            insertDesignTask("task-other-owner", "someone-else", "COMPLETED", "1K", "FAST");

            var result = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-other-owner\", \"email\": \"buyer@example.com\"}")
                    .exchange();

            assertThat(result).hasStatus(403);
        }

        @Test
        @DisplayName("PROD-18: send-list for a non-existent task → 404")
        void shouldReturn404ForMissingTask() {
            var result = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"no-such-task\", \"email\": \"buyer@example.com\"}")
                    .exchange();

            assertThat(result).hasStatus(404);
        }

        @Test
        @DisplayName("PROD-19: send-list for own completed task with no matched products → 204")
        void shouldReturnNoContentWhenNoProducts() {
            insertDesignTask("task-own-no-products", CURRENT_USER_ID, "COMPLETED", "1K", "FAST");

            var result = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-own-no-products\", \"email\": \"buyer@example.com\"}")
                    .exchange();

            assertThat(result).hasStatus(204);
        }

        @Test
        @DisplayName("PROD-20: send-list for a task that hasn't completed yet → 409")
        void shouldRejectSendListForIncompleteTask() {
            insertDesignTask("task-processing", CURRENT_USER_ID, "PROCESSING", "1K", "FAST");

            var result = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-processing\", \"email\": \"buyer@example.com\"}")
                    .exchange();

            assertThat(result).hasStatus(409);
        }

        @Test
        @DisplayName("PROD-21: repeating the same Idempotency-Key short-circuits instead of re-evaluating")
        void shouldShortCircuitOnRepeatedIdempotencyKey() {
            insertDesignTask("task-idempotent", CURRENT_USER_ID, "COMPLETED", "1K", "FAST");
            jdbcTemplate.update(
                    "UPDATE designgen.design_task SET products = ? WHERE task_id = ?",
                    "[{\"productId\":\"prod-idem\",\"name\":\"Sofa\",\"purchaseUrl\":\"https://x\"}]",
                    "task-idempotent");

            var first = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .header("Idempotency-Key", "key-1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-idempotent\", \"email\": \"buyer@example.com\"}")
                    .exchange();
            assertThat(first).hasStatusOk();

            // Flip the task to a non-completed status: a real re-evaluation of this request would now
            // 409, so getting 200 below proves the repeat was served from the idempotency cache instead
            // of re-running ownership/status/product checks.
            jdbcTemplate.update(
                    "UPDATE designgen.design_task SET status = 'PROCESSING' WHERE task_id = ?",
                    "task-idempotent");

            var second = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .header("Idempotency-Key", "key-1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-idempotent\", \"email\": \"buyer@example.com\"}")
                    .exchange();
            assertThat(second).hasStatusOk();
        }

        @Test
        @DisplayName("PROD-22: a second request racing in with the same Idempotency-Key while the first "
                + "is still in flight is rejected (409) instead of also sending the email")
        void shouldRejectConcurrentRequestWithSameIdempotencyKey() {
            insertDesignTask("task-racing", CURRENT_USER_ID, "COMPLETED", "1K", "FAST");
            jdbcTemplate.update(
                    "UPDATE designgen.design_task SET products = ? WHERE task_id = ?",
                    "[{\"productId\":\"prod-race\",\"name\":\"Sofa\",\"purchaseUrl\":\"https://x\"}]",
                    "task-racing");

            // Simulates the window between another request's getExistingResponse (miss) and its own
            // tryAcquire: the lock is already held, so this request must not proceed to send a second email.
            assertThat(idempotencyService.tryAcquire(CURRENT_USER_ID, "key-race")).isTrue();

            var racing = mockMvcTester.post()
                    .uri("/api/v1/products/send-list")
                    .header("Idempotency-Key", "key-race")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"taskId\": \"task-racing\", \"email\": \"buyer@example.com\"}")
                    .exchange();

            assertThat(racing).hasStatus(409);
        }
    }
}
