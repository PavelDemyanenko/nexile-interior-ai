package com.designgen.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.designgen.api.BaseIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The free manual generation is off by default ({@code manual.free-generation.enabled=false}
 * from application-test.yml, not overridden here). This verifies the flag gates only
 * new claims (ManualGenerationController) and, separately, that the operator queue
 * (ManualTaskAdminController) requires ADMIN regardless of the flag - the two things
 * this design deliberately keeps independent (see ManualGenerationService).
 */
@DisplayName("Manual generation feature flag Integration Tests")
class ManualGenerationFeatureFlagIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, "manual-flag@test.com", "manualflaguser", "USER");
    }

    @Test
    @DisplayName("MGEN-FLAG-01: claiming is rejected when the flag is off")
    void shouldRejectClaimWhenDisabled() throws Exception {
        String json = "{\"imagePath\":\"/test/image.jpg\",\"presetSlug\":\"scandi\"}";

        var result = mockMvcTester.post()
                .uri("/api/v1/design/generate-free-manual")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();

        assertThat(result).hasStatus(403);
        assertThat(result.getResponse().getContentAsString()).contains("PROC_3009");
    }

    @Test
    @DisplayName("MGEN-FLAG-02: eligibility reflects the disabled flag with a plain 200, not an error")
    void eligibilityReflectsDisabledFlag() throws Exception {
        var result = mockMvcTester.get()
                .uri("/api/v1/design/generate-free-manual/eligibility")
                .exchange();

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getContentAsString()).contains("\"available\":false");
    }

    @Test
    @DisplayName("MGEN-FLAG-03: operator queue is unreachable without ADMIN role")
    void adminEndpointsRequireAdminRole() {
        var result = mockMvcTester.get()
                .uri("/api/v1/admin/manual-tasks")
                .exchange();

        assertThat(result).hasStatus(403);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("MGEN-FLAG-04: operator queue stays reachable to ADMIN even while the flag is off")
    void adminListWorksRegardlessOfFlag() throws Exception {
        var result = mockMvcTester.get()
                .uri("/api/v1/admin/manual-tasks")
                .exchange();

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getContentAsString()).contains("\"content\"");
    }
}
