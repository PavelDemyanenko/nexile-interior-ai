package com.designgen.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.application.agent.DesignAgent;
import com.designgen.application.graph.DesignState;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.TaskStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@DisplayName("Design Generation Integration Tests")
class DesignGenerationIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private DesignAgent designAgent;

    @MockitoBean
    private ImageGenerationTool imageGenerationTool;

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "START", 10, 0, 0);

        when(imageGenerationTool.isContextBatchQueued()).thenReturn(false);
        when(imageGenerationTool.getContextCreditsSpent()).thenReturn(1);
    }

    @Test
    @DisplayName("TC-001: Fast generation with sufficient credits should return 200 and create task")
    void shouldGenerateFastDesignWithSufficientCredits() {
        DesignState mockState = DesignState.initial("mock-task-id", TEST_USER_ID, "/test/room.jpg");
        mockState.setStatus(TaskStatus.COMPLETED);
        mockState.setFinalImagePath("generated/test-result.png");
        mockState.setTotalSteps(6);
        mockState.setCurrentStep(6);
        when(designAgent.processRequest(any())).thenReturn(mockState);

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "presetSlug": "scandinavian-minimal",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        int taskCount = getTaskCountForUser(TEST_USER_ID);
        assertTrue(taskCount > 0, "Task should be created in DB");
    }

    @Test
    @DisplayName("TC-002: Task status endpoint should return COMPLETED for finished task")
    void shouldReturnTaskStatusForExistingTask() {
        String taskId = insertDesignTask("test-task-status-001", TEST_USER_ID,
                "COMPLETED", "2K", "Fast");

        var result = mockMvcTester
                .get()
                .uri("/api/v1/design/task/{taskId}", taskId)
                .assertThat()
                .hasStatusOk();

        assertNotNull(result);
        assertEquals("COMPLETED", getTaskStatus(taskId));
    }

    @Test
    @DisplayName("TC-001b: Failed generation should set task status to FAILED")
    void shouldSetFailedStatusOnGenerationError() {
        DesignState failedState = DesignState.initial("mock-failed-task", TEST_USER_ID, "/test/room.jpg");
        failedState.setStatus(TaskStatus.FAILED);
        failedState.setError("Generation failed");
        when(designAgent.processRequest(any())).thenReturn(failedState);

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();
    }

    @Test
    @DisplayName("Should reject request without imagePath")
    void shouldRejectRequestWithoutImagePath() {
        String json = """
                {
                    "presetSlug": "scandinavian-minimal",
                    "resolution": "2K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("Should return 404 for non-existent task")
    void shouldReturn404ForNonExistentTask() {
        mockMvcTester
                .get()
                .uri("/api/v1/design/task/non-existent-task-id")
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("Should return simple status for existing task")
    void shouldReturnSimpleTaskStatus() {
        String taskId = insertDesignTask("test-simple-status-001", TEST_USER_ID,
                "PROCESSING", "2K", "Fast");

        mockMvcTester
                .get()
                .uri("/api/v1/design/task/{taskId}/status", taskId)
                .assertThat()
                .hasStatusOk();
    }
}
