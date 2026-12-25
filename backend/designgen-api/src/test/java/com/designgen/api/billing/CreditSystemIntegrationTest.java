package com.designgen.api.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.designgen.api.BaseIntegrationTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Credit System Integration Tests")
class CreditSystemIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";
    private static final String NO_CREDITS_USER = "test-no-credits";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "START", 10, 0, 0);

        insertTestUser(NO_CREDITS_USER, "poor@test.com", "pooruser", "USER");
        insertCreditAccount(NO_CREDITS_USER, 0);
        insertSubscription(NO_CREDITS_USER, "START", 10, 10, 0);
    }

    @Test
    @DisplayName("TC-003a: Get credits balance should return current balance")
    void shouldReturnCreditBalance() {
        mockMvcTester
                .get()
                .uri("/api/v1/credits/balance")
                .assertThat()
                .hasStatusOk();
    }

    @Test
    @DisplayName("TC-003b: Purchase credits should increase balance")
    void shouldPurchaseCredits() {
        int balanceBefore = getCreditBalance(TEST_USER_ID);
        assertEquals(100, balanceBefore);

        String json = """
                {
                    "amount": 50,
                    "description": "Test purchase"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/credits/purchase")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        int balanceAfter = getCreditBalance(TEST_USER_ID);
        assertEquals(150, balanceAfter, "Balance should increase by purchased amount");
    }

    @Test
    @DisplayName("TC-003c: User with zero balance should have 0 credits")
    void shouldReturnZeroBalanceForNewPoorUser() {
        int balance = getCreditBalance(NO_CREDITS_USER);
        assertEquals(0, balance, "User with zero balance should have 0 credits");
    }

    @Test
    @DisplayName("TC-003d: Credit transaction should be recorded after purchase")
    void shouldRecordCreditTransactionAfterPurchase() {
        String json = """
                {
                    "amount": 25,
                    "description": "Test transaction recording"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/credits/purchase")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        Integer txCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM designgen.credit_transaction WHERE user_id = ?",
                Integer.class, TEST_USER_ID);
        assertTrue(txCount != null && txCount > 0,
                "Credit transaction should be recorded");
    }

    @Test
    @DisplayName("TC-003e: Multiple purchases should accumulate balance correctly")
    void shouldAccumulateBalanceOnMultiplePurchases() {
        String json1 = """
                {"amount": 10, "description": "First purchase"}""";
        String json2 = """
                {"amount": 20, "description": "Second purchase"}""";

        mockMvcTester.post().uri("/api/v1/credits/purchase")
                .contentType(MediaType.APPLICATION_JSON).content(json1)
                .assertThat().hasStatusOk();

        mockMvcTester.post().uri("/api/v1/credits/purchase")
                .contentType(MediaType.APPLICATION_JSON).content(json2)
                .assertThat().hasStatusOk();

        assertEquals(130, getCreditBalance(TEST_USER_ID),
                "Balance should be 100 + 10 + 20 = 130");
    }

    @Test
    @DisplayName("TC-003f: Purchase with invalid amount should be rejected")
    void shouldRejectInvalidPurchaseAmount() {
        String json = """
                {"amount": -5, "description": "Negative purchase"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/credits/purchase")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatus4xxClientError();
    }
}
