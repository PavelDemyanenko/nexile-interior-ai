package com.designgen.api.batch;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.domain.model.TaskStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Batch Callback Integration Tests")
class BatchCallbackIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private ImageGenerationTool imageGenerationTool;

    private static final String TEST_USER_ID = "test-user-1";
    private static final String BATCH_JOB_NAME = "batch-jobs/designgen-batch-test-001";

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, "test@example.com", "testuser", "USER");
        insertCreditAccount(TEST_USER_ID, 100);
        insertSubscription(TEST_USER_ID, "STUDIO", 200, 0, 0);
    }

    @Test
    @DisplayName("TC-008: Batch callback without secret should return 403")
    void shouldRejectCallbackWithoutSecret() {
        String payload = """
                {"name": "%s"}""".formatted(BATCH_JOB_NAME);

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("TC-009: Batch callback with wrong secret should return 403")
    void shouldRejectCallbackWithWrongSecret() {
        String payload = """
                {"name": "%s"}""".formatted(BATCH_JOB_NAME);

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/wrong-secret")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("TC-010: Batch callback without batchJobName should return 400")
    void shouldRejectCallbackWithoutBatchJobName() {
        String payload = """
                {"someField": "value"}""";

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/test-secret-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus4xxClientError();
    }

    @Test
    @DisplayName("TC-011: Successful batch callback should complete RELAX tasks")
    void shouldCompleteRelaxTaskOnSuccessfulBatchCallback() {
        String taskId = insertDesignTask("batch-task-001", TEST_USER_ID,
                "RELAX", "2K", "Relax");

        jdbcTemplate.update(
                "UPDATE designgen.design_task SET mode = 'Relax' WHERE task_id = ?",
                taskId);
        jdbcTemplate.update(
                "INSERT INTO designgen.task_metadata (task_id, key, value) " +
                        "SELECT id, 'batchJobName', ? FROM designgen.design_task WHERE task_id = ?",
                BATCH_JOB_NAME, taskId);

        ImageGenerationTool.BatchImageResult imageResult =
                new ImageGenerationTool.BatchImageResult(
                        taskId, TEST_USER_ID, "2K", "Relax",
                        "generated/batch-result.png", null);
        ImageGenerationTool.BatchJobCheckResult checkResult =
                new ImageGenerationTool.BatchJobCheckResult(
                        ImageGenerationTool.BatchJobStatus.SUCCEEDED,
                        List.of(imageResult), null);

        when(imageGenerationTool.checkBatchJob(anyString())).thenReturn(checkResult);
        when(imageGenerationTool.spendCreditsForBatch(anyString(), any(), any(), any()))
                .thenReturn(true);
        when(imageGenerationTool.calculateBatchCost(any(), any(), any())).thenReturn(1);

        String payload = """
                {"name": "%s"}""".formatted(BATCH_JOB_NAME);

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/test-secret-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatusOk();

        assertEquals("COMPLETED", getTaskStatus(taskId),
                "Task should be COMPLETED after successful batch callback");

        verify(imageGenerationTool).checkBatchJob(BATCH_JOB_NAME);
        verify(imageGenerationTool).spendCreditsForBatch(eq(TEST_USER_ID), any(), any(), any());
        verify(imageGenerationTool).calculateBatchCost(any(), any(), any());
    }

    @Test
    @DisplayName("TC-012: Failed batch callback should mark RELAX tasks as FAILED")
    void shouldFailRelaxTasksOnFailedBatchCallback() {
        String taskId = insertDesignTask("batch-task-failed-001", TEST_USER_ID,
                "RELAX", "2K", "Relax");

        jdbcTemplate.update(
                "INSERT INTO designgen.task_metadata (task_id, key, value) " +
                        "SELECT id, 'batchJobName', ? FROM designgen.design_task WHERE task_id = ?",
                BATCH_JOB_NAME, taskId);

        ImageGenerationTool.BatchJobCheckResult checkResult =
                new ImageGenerationTool.BatchJobCheckResult(
                        ImageGenerationTool.BatchJobStatus.FAILED,
                        null, "Batch processing failed");

        when(imageGenerationTool.checkBatchJob(anyString())).thenReturn(checkResult);

        String payload = """
                {"name": "%s"}""".formatted(BATCH_JOB_NAME);

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/test-secret-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatusOk();

        assertEquals("FAILED", getTaskStatus(taskId),
                "Task should be FAILED after batch failure");

        verify(imageGenerationTool).checkBatchJob(BATCH_JOB_NAME);
        verify(imageGenerationTool, never()).spendCreditsForBatch(anyString(), any(), any(), any());
    }

    @Test
    @DisplayName("TC-013: Batch callback for running job should return 200 without changing task")
    void shouldReturnOkForRunningBatchJob() {
        String taskId = insertDesignTask("batch-task-running-001", TEST_USER_ID,
                "RELAX", "2K", "Relax");

        ImageGenerationTool.BatchJobCheckResult checkResult =
                new ImageGenerationTool.BatchJobCheckResult(
                        ImageGenerationTool.BatchJobStatus.RUNNING,
                        null, null);

        when(imageGenerationTool.checkBatchJob(anyString())).thenReturn(checkResult);

        String payload = """
                {"name": "%s"}""".formatted(BATCH_JOB_NAME);

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/test-secret-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatusOk();

        assertEquals("RELAX", getTaskStatus(taskId),
                "Task should remain RELAX while batch is running");

        verify(imageGenerationTool).checkBatchJob(BATCH_JOB_NAME);
        verify(imageGenerationTool, never()).spendCreditsForBatch(anyString(), any(), any(), any());
    }

    @Test
    @DisplayName("TC-014: Batch callback with insufficient credits should fail task")
    void shouldFailTaskWhenInsufficientCreditsForBatch() {
        String taskId = insertDesignTask("batch-task-nocredits-001", TEST_USER_ID,
                "RELAX", "2K", "Relax");

        jdbcTemplate.update(
                "INSERT INTO designgen.task_metadata (task_id, key, value) " +
                        "SELECT id, 'batchJobName', ? FROM designgen.design_task WHERE task_id = ?",
                BATCH_JOB_NAME, taskId);

        insertCreditAccount(TEST_USER_ID, 0);

        ImageGenerationTool.BatchImageResult imageResult =
                new ImageGenerationTool.BatchImageResult(
                        taskId, TEST_USER_ID, "2K", "Relax",
                        "generated/batch-nocredits.png", null);
        ImageGenerationTool.BatchJobCheckResult checkResult =
                new ImageGenerationTool.BatchJobCheckResult(
                        ImageGenerationTool.BatchJobStatus.SUCCEEDED,
                        List.of(imageResult), null);

        when(imageGenerationTool.checkBatchJob(anyString())).thenReturn(checkResult);
        when(imageGenerationTool.spendCreditsForBatch(anyString(), any(), any(), any()))
                .thenReturn(false);
        when(imageGenerationTool.calculateBatchCost(any(), any(), any())).thenReturn(1);

        String payload = """
                {"name": "%s"}""".formatted(BATCH_JOB_NAME);

        mockMvcTester
                .post()
                .uri("/api/v1/internal/batch-callback/test-secret-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatusOk();

        assertEquals("FAILED", getTaskStatus(taskId),
                "Task should be FAILED when insufficient credits for batch");

        verify(imageGenerationTool).spendCreditsForBatch(eq(TEST_USER_ID), any(), any(), any());
        verify(imageGenerationTool).calculateBatchCost(any(), any(), any());
    }
}
