package com.designgen.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.application.agent.DesignAgent;
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.CreditManager;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.TaskStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Design Controller Integration Tests")
class DesignControllerIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private DesignAgent designAgent;

    @MockitoBean
    private ImageGenerationTool imageGenerationTool;

    @MockitoBean
    private CreditManager creditManager;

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
        when(creditManager.hasEnoughCredits(anyString(), anyInt())).thenReturn(true);
    }

    @Test
    @DisplayName("DC-01: Fast generation → 200, task COMPLETED, gallery saved, credits recorded")
    void shouldGenerateDesignAndVerifySideEffects() {
        DesignState mockState = DesignState.initial("mock-task-id", TEST_USER_ID, "/test/room.jpg");
        mockState.setStatus(TaskStatus.COMPLETED);
        mockState.setFinalImagePath("generated/test-result.png");
        mockState.setTotalSteps(6);
        mockState.setCurrentStep(6);
        mockState.setCreditsSpent(1);
        when(designAgent.processRequest(any())).thenReturn(mockState);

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

        assertThat(getTaskCountForUser(TEST_USER_ID)).isEqualTo(1);
        assertThat(getGalleryCountForUser(TEST_USER_ID)).isEqualTo(1);
        verify(creditManager).recordUsage(eq(TEST_USER_ID), eq(1), eq(true));
    }

    @Test
    @DisplayName("DC-02: Generation fails → 200, task FAILED, credits refunded")
    void shouldSetFailedAndRefundOnGenerationError() {
        DesignState failedState = DesignState.initial("mock-task-id", TEST_USER_ID, "/test/room.jpg");
        failedState.setStatus(TaskStatus.FAILED);
        failedState.setError("AI service unavailable");
        failedState.setCreditsSpent(3);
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

        assertThat(getTaskCountForUser(TEST_USER_ID)).isEqualTo(1);
        verify(creditManager).refundGeneration(eq(TEST_USER_ID), eq(3), eq(true));
    }

    @Test
    @DisplayName("DC-03: Missing imagePath → 4xx, no task created")
    void shouldRejectRequestWithoutImagePath() {
        String json = """
                {"presetSlug": "scandinavian-minimal", "resolution": "2K", "mode": "Fast"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatus4xxClientError();

        assertThat(getTaskCountForUser(TEST_USER_ID)).isEqualTo(0);
    }

    @Test
    @DisplayName("DC-04: Get task status for existing task → 200")
    void shouldReturnTaskStatusForExistingTask() {
        String taskId = insertDesignTask("test-task-status-001", TEST_USER_ID,
                "COMPLETED", "2K", "Fast");

        mockMvcTester
                .get()
                .uri("/api/v1/design/task/{taskId}", taskId)
                .assertThat()
                .hasStatusOk();
    }

    @Test
    @DisplayName("DC-05: Get non-existent task → 4xx")
    void shouldReturn404ForNonExistentTask() {
        mockMvcTester
                .get()
                .uri("/api/v1/design/task/non-existent-task-id")
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("DC-06: Get simple status for existing task → 200")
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
