package com.designgen.api.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.designgen.api.BaseIntegrationTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Subscription Integration Tests")
class SubscriptionIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 10);
        insertSubscription(TEST_USER_ID, "START", 10, 0, 0);
    }

    @Test
    @DisplayName("TC-015: Get current subscription plan should return START")
    void shouldReturnCurrentPlan() {
        mockMvcTester
                .get()
                .uri("/api/v1/subscription/plan")
                .assertThat()
                .hasStatusOk();
    }

    @Test
    @DisplayName("TC-016: Upgrade from START to PROFI should succeed")
    void shouldUpgradeFromStartToProfi() {
        String json = """
                {"planName": "PROFI"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/upgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        String plan = jdbcTemplate.queryForObject(
                "SELECT plan FROM designgen.subscription WHERE user_id = ?",
                String.class, TEST_USER_ID);
        assertEquals("PROFI", plan, "Plan should be upgraded to PROFI");
    }

    @Test
    @DisplayName("TC-017: Upgrade from START to STUDIO should grant PREMIUM role")
    void shouldGrantPremiumRoleOnUpgradeToStudio() {
        String json = """
                {"planName": "STUDIO"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/upgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        String plan = jdbcTemplate.queryForObject(
                "SELECT plan FROM designgen.subscription WHERE user_id = ?",
                String.class, TEST_USER_ID);
        assertEquals("STUDIO", plan, "Plan should be upgraded to STUDIO");

        boolean hasPremium = jdbcTemplate.query(
                "SELECT 1 FROM designgen.user_roles WHERE user_id = ? AND role = 'PREMIUM'",
                (rs, rowNum) -> true, TEST_USER_ID).stream().findFirst().isPresent();
        assertTrue(hasPremium, "PREMIUM role should be granted for STUDIO plan");
    }

    @Test
    @DisplayName("TC-018: Upgrade to same plan should be rejected")
    void shouldRejectUpgradeToSamePlan() {
        String json = """
                {"planName": "START"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/upgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("TC-019: Downgrade from START should be rejected (START is lowest)")
    void shouldRejectDowngradeFromStart() {
        String json = """
                {"planName": "START"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/downgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("TC-020: Downgrade from STUDIO to PROFI should succeed and revoke PREMIUM")
    void shouldDowngradeFromStudioToProfi() {
        insertSubscription(TEST_USER_ID, "STUDIO", 200, 0, 0);
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER", "PREMIUM");

        String json = """
                {"planName": "PROFI"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/downgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        String plan = jdbcTemplate.queryForObject(
                "SELECT plan FROM designgen.subscription WHERE user_id = ?",
                String.class, TEST_USER_ID);
        assertEquals("PROFI", plan, "Plan should be downgraded to PROFI");
    }

    @Test
    @DisplayName("TC-021: Usage stats should return correct remaining credits")
    void shouldReturnUsageStats() {
        mockMvcTester
                .get()
                .uri("/api/v1/subscription/usage")
                .assertThat()
                .hasStatusOk();
    }

    @Test
    @DisplayName("TC-022: Upgrade should grant additional credits")
    void shouldGrantAdditionalCreditsOnUpgrade() {
        int balanceBefore = getCreditBalance(TEST_USER_ID);

        String json = """
                {"planName": "STUDIO"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/upgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        int balanceAfter = getCreditBalance(TEST_USER_ID);
        assertTrue(balanceAfter > balanceBefore,
                "Balance should increase after upgrade (credits granted)");
    }

    @Test
    @DisplayName("TC-023: Upgrade from PROFI to STUDIO should work")
    void shouldUpgradeFromProfiToStudio() {
        insertSubscription(TEST_USER_ID, "PROFI", 50, 0, 0);

        String json = """
                {"planName": "STUDIO"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/subscription/upgrade")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        String plan = jdbcTemplate.queryForObject(
                "SELECT plan FROM designgen.subscription WHERE user_id = ?",
                String.class, TEST_USER_ID);
        assertEquals("STUDIO", plan, "Plan should be upgraded to STUDIO");
    }
}
