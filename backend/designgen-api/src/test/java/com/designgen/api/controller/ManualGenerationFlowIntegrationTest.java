package com.designgen.api.controller;

import java.sql.Timestamp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end coverage of the claim -> operator-complete/reject flow, with the
 * feature flag on (unlike ManualGenerationFeatureFlagIntegrationTest, which
 * covers the flag itself).
 */
@DisplayName("Manual generation claim/complete/reject flow Integration Tests")
@TestPropertySource(properties = "manual.free-generation.enabled=true")
class ManualGenerationFlowIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        cleanDatabase();
    }

    private String body(org.springframework.test.web.servlet.assertj.MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String extractTaskId(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return node.get("taskId").asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse taskId from: " + json, e);
        }
    }

    private String claim() {
        String json = "{\"imagePath\":\"/test/image.jpg\",\"presetSlug\":\"scandi\",\"customPrompt\":\"add a fireplace\"}";
        var result = mockMvcTester.post()
                .uri("/api/v1/design/generate-free-manual")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
        assertThat(result).hasStatus(202);
        return extractTaskId(body(result));
    }

    @Test
    @DisplayName("MGEN-FLOW-01: a user with no app_user row gets ACCOUNT_REQUIRED, not 'already used'")
    void guestWithNoAccountGetsAccountRequired() throws Exception {
        String json = "{\"imagePath\":\"/test/image.jpg\",\"presetSlug\":\"scandi\"}";

        var result = mockMvcTester.post()
                .uri("/api/v1/design/generate-free-manual")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();

        assertThat(result).hasStatus(403);
        assertThat(result.getResponse().getContentAsString()).contains("USER_1006");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("MGEN-FLOW-02: happy path - claim creates AWAITING_OPERATOR with no credit deduction, complete finishes it")
    void happyPathClaimThenComplete() throws Exception {
        // @WithMockUser only affects @PreAuthorize checks (needed below for the admin
        // endpoint) - MockCurrentUserProvider still resolves the "current user" as
        // TEST_USER_ID regardless, so the claim below is unaffected by the role.
        insertTestUser(TEST_USER_ID, "manual-flow@test.com", "manualflowuser", "USER");
        insertCreditAccount(TEST_USER_ID, 10);

        String taskId = claim();

        assertThat(getTaskStatus(taskId)).isEqualTo("AWAITING_OPERATOR");
        assertThat(getCreditBalance(TEST_USER_ID)).isEqualTo(10);

        // A second claim by the same user must fail - right already used.
        String secondClaimJson = "{\"imagePath\":\"/test/image2.jpg\"}";
        var secondClaim = mockMvcTester.post()
                .uri("/api/v1/design/generate-free-manual")
                .contentType(MediaType.APPLICATION_JSON)
                .content(secondClaimJson)
                .exchange();
        assertThat(secondClaim).hasStatus(409);
        assertThat(secondClaim.getResponse().getContentAsString()).contains("PROC_3010");

        byte[] resultBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
        MockMultipartFile file = new MockMultipartFile("file", "result.jpg", MediaType.IMAGE_JPEG_VALUE, resultBytes);

        var complete = mockMvcTester.post()
                .uri("/api/v1/admin/manual-tasks/" + taskId + "/complete")
                .multipart()
                .file(file)
                .exchange();
        assertThat(complete).hasStatusOk();

        assertThat(getTaskStatus(taskId)).isEqualTo("COMPLETED");
        String finalImagePath = jdbcTemplate.queryForObject(
                "SELECT final_image_path FROM designgen.design_task WHERE task_id = ?", String.class, taskId);
        assertThat(finalImagePath).contains("manual-results/" + taskId);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("MGEN-FLOW-03: a second complete() on an already-completed task is rejected, not silently overwritten")
    void doubleCompleteIsRejected() throws Exception {
        insertTestUser(TEST_USER_ID, "manual-flow2@test.com", "manualflowuser2", "USER");
        String taskId = claim();

        byte[] bytes = new byte[]{1, 2, 3};
        MockMultipartFile file1 = new MockMultipartFile("file", "a.jpg", MediaType.IMAGE_JPEG_VALUE, bytes);
        var first = mockMvcTester.post()
                .uri("/api/v1/admin/manual-tasks/" + taskId + "/complete")
                .multipart()
                .file(file1)
                .exchange();
        assertThat(first).hasStatusOk();

        MockMultipartFile file2 = new MockMultipartFile("file", "b.jpg", MediaType.IMAGE_JPEG_VALUE, bytes);
        var second = mockMvcTester.post()
                .uri("/api/v1/admin/manual-tasks/" + taskId + "/complete")
                .multipart()
                .file(file2)
                .exchange();
        assertThat(second).hasStatus(409);
        assertThat(second.getResponse().getContentAsString()).contains("PROC_3011");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("MGEN-FLOW-04: reject restores the free-generation right so the user can claim again")
    void rejectRestoresRightAndAllowsReclaim() {
        insertTestUser(TEST_USER_ID, "manual-flow3@test.com", "manualflowuser3", "USER");
        String taskId = claim();

        var reject = mockMvcTester.post()
                .uri("/api/v1/admin/manual-tasks/" + taskId + "/reject")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"photo too dark\"}")
                .exchange();
        assertThat(reject).hasStatusOk();
        assertThat(getTaskStatus(taskId)).isEqualTo("FAILED");

        Timestamp claimedAt = jdbcTemplate.queryForObject(
                "SELECT free_manual_generation_claimed_at FROM designgen.app_user WHERE user_id = ?",
                Timestamp.class, TEST_USER_ID);
        assertThat(claimedAt).isNull();

        String secondTaskId = claim();
        assertThat(secondTaskId).isNotEqualTo(taskId);
        assertThat(getTaskStatus(secondTaskId)).isEqualTo("AWAITING_OPERATOR");
    }
}
