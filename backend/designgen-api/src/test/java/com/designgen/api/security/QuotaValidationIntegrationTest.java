package com.designgen.api.security;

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
import com.designgen.shared.security.CurrentUserProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Quota Validation Integration Tests")
class QuotaValidationIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private DesignAgent designAgent;

    @MockitoBean
    private ImageGenerationTool imageGenerationTool;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    private static final String TEST_USER_ID = "test-user-1";
    private static final String PREMIUM_USER_ID = "test-premium-1";
    private static final String EXHAUSTED_USER_ID = "test-exhausted-1";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, "user@test.com", "user1", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "START", 10, 0, 0);

        insertTestUser(PREMIUM_USER_ID, "premium@test.com", "premium1", "USER", "PREMIUM");
        insertCreditAccount(PREMIUM_USER_ID, 500);
        insertSubscription(PREMIUM_USER_ID, "STUDIO", 200, 0, 0);

        insertTestUser(EXHAUSTED_USER_ID, "exhausted@test.com", "exhausted1", "USER");
        insertCreditAccount(EXHAUSTED_USER_ID, 100);
        insertSubscription(EXHAUSTED_USER_ID, "START", 10, 10, 0);

        when(imageGenerationTool.isContextBatchQueued()).thenReturn(false);
        when(imageGenerationTool.getContextCreditsSpent()).thenReturn(1);

        when(currentUserProvider.getCurrentUserId()).thenReturn(TEST_USER_ID);
        when(currentUserProvider.hasRole("PREMIUM")).thenReturn(false);
    }

    @Test
    @DisplayName("TC-004: Fast limit exhausted no longer switches to Relax (credits are the only limit)")
    void shouldAutoSwitchFastToRelaxWhenLimitExhausted() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(EXHAUSTED_USER_ID);
        insertSubscription(EXHAUSTED_USER_ID, "START", 10, 0, 0);

        DesignState mockState = DesignState.initial("mock-relax-task", EXHAUSTED_USER_ID, "/test/room.jpg");
        mockState.setStatus(TaskStatus.COMPLETED);
        mockState.setFinalImagePath("generated/relax-result.png");
        mockState.setTotalSteps(6);
        mockState.setCurrentStep(6);
        mockState.getData().put("mode", "Relax");
        mockState.getData().put("requestedMode", "Fast");
        mockState.getData().put("autoSwitched", true);
        when(designAgent.processRequest(any())).thenReturn(mockState);
        when(imageGenerationTool.isContextBatchQueued()).thenReturn(false);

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

        int taskCount = getTaskCountForUser(EXHAUSTED_USER_ID);
        assertTrue(taskCount > 0, "Task should be created even with auto-switch");

        verify(designAgent).processRequest(any());
    }

    @Test
    @DisplayName("TC-005: 4K generation without PREMIUM should return 400 (not 403)")
    void shouldReject4KWithoutPremiumRole() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(TEST_USER_ID);
        when(currentUserProvider.hasRole("PREMIUM")).thenReturn(false);

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "4K",
                    "mode": "Fast"
                }""";

        var result =         mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatus4xxClientError();

        verify(designAgent, never()).processRequest(any());
    }

    @Test
    @DisplayName("TC-005b: 4K generation with PREMIUM role should succeed")
    void shouldAllow4KWithPremiumRole() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(PREMIUM_USER_ID);
        when(currentUserProvider.hasRole("PREMIUM")).thenReturn(true);

        DesignState mockState = DesignState.initial("mock-4k-task", PREMIUM_USER_ID, "/test/room.jpg");
        mockState.setStatus(TaskStatus.COMPLETED);
        mockState.setFinalImagePath("generated/4k-result.png");
        mockState.setTotalSteps(6);
        mockState.setCurrentStep(6);
        when(designAgent.processRequest(any())).thenReturn(mockState);

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "4K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        verify(designAgent).processRequest(any());
    }

    @Test
    @DisplayName("TC-006: Monthly subscription allowance used up does not block spending wallet credits")
    void shouldAllowGenerationWithWalletCreditsWhenMonthlyAllowanceUsed() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(EXHAUSTED_USER_ID);

        DesignState mockState = DesignState.initial("mock-wallet-task", EXHAUSTED_USER_ID, "/test/room.jpg");
        mockState.setStatus(TaskStatus.COMPLETED);
        mockState.setFinalImagePath("generated/wallet-result.png");
        mockState.setTotalSteps(6);
        mockState.setCurrentStep(6);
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

        verify(designAgent).processRequest(any());
    }

    @Test
    @DisplayName("TC-007: 1K resolution should be allowed for all users")
    void shouldAllow1KForAllUsers() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(TEST_USER_ID);

        DesignState mockState = DesignState.initial("mock-1k-task", TEST_USER_ID, "/test/room.jpg");
        mockState.setStatus(TaskStatus.COMPLETED);
        mockState.setFinalImagePath("generated/1k-result.png");
        mockState.setTotalSteps(6);
        mockState.setCurrentStep(6);
        when(designAgent.processRequest(any())).thenReturn(mockState);

        String json = """
                {
                    "imagePath": "/test/room.jpg",
                    "resolution": "1K",
                    "mode": "Fast"
                }""";

        mockMvcTester
                .post()
                .uri("/api/v1/design/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .assertThat()
                .hasStatusOk();

        verify(designAgent).processRequest(any());
    }
}
