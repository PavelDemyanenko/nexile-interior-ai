package com.designgen.application.ai;

import java.util.List;
import java.util.Map;

import com.designgen.domain.model.Resolution;

/**
 * Unified abstraction over AI image-generation providers (Google GenAI,
 * Anthropic, OpenAI, mock, …). Business logic (LangGraph4j ReAct loop,
 * {@code ImageGenerationTool}, {@code BatchAggregator}) depends solely on
 * this interface — no vendor SDK classes leak into the application layer.
 *
 * <p>Switching providers is a one-line change in {@code application.yml}:
 * <pre>
 *   llm.provider: google-genai   # or "mock", "anthropic", …
 * </pre>
 *
 * <p>The active {@link AiGateway} bean is selected by Spring's
 * {@code @ConditionalOnProperty} / {@code @ConditionalOnMissingBean} mechanism.
 */
public interface AiGateway {

    /**
     * Generates a single design image (Fast path).
     *
     * @param request prompt, temperature and optional model override
     * @return generated image bytes together with a JSON description
     *         containing {@code description}, {@code style} and {@code items[]}
     */
    GenerationResult generateDesign(GenerationRequest request);

    /**
     * Submits a batch of generation requests (Relax path).
     *
     * @param request batch items, display name and optional webhook config
     * @return the provider-assigned batch job name used for later polling
     */
    BatchJobResult submitBatch(BatchRequest request);

    /**
     * Polls the status of a previously submitted batch job.
     *
     * @param jobName the job name returned by {@link #submitBatch}
     * @return status ({@code SUCCEEDED}, {@code RUNNING}, {@code FAILED})
     *         and, on success, one {@link BatchImageResult} per batch item
     */
    BatchJobCheckResult checkBatchJob(String jobName);

    // ─────────────────────────── DTOs ───────────────────────────

    /** Request for a single Fast-path image generation. */
    record GenerationRequest(String prompt, float temperature, String model,
                              HybridPromptContext hybridContext,
                              String systemPrompt,
                              String userImagePath,
                              Resolution resolution) {

        public GenerationRequest(String prompt, float temperature, String model) {
            this(prompt, temperature, model, null, null, null, null);
        }

        public GenerationRequest(String prompt, float temperature, String model,
                                  HybridPromptContext hybridContext) {
            this(prompt, temperature, model, hybridContext, null, null, null);
        }
    }

    /** Result of a single Fast-path generation. */
    record GenerationResult(byte[] imageBytes, String description) {}

    /** A single item inside a batch submission. */
    record BatchItem(String id, String prompt, Map<String, String> metadata, Resolution resolution) {

        public BatchItem(String id, String prompt, Map<String, String> metadata) {
            this(id, prompt, metadata, null);
        }
    }

    /** Request for submitting a batch of generation jobs. */
    record BatchRequest(
            String displayName,
            List<BatchItem> items,
            String webhookUrl,
            String webhookSecret,
            float temperature,
            String model) {}

    /** Result of a batch submission — contains the provider-assigned job name. */
    record BatchJobResult(String jobName) {}

    /** Result of polling a batch job: raw image bytes per item (S3 upload is caller's responsibility). */
    record BatchImageResult(String id, Map<String, String> metadata, byte[] imageBytes, String error) {}

    /** Aggregate result of {@link #checkBatchJob}. */
    record BatchJobCheckResult(BatchStatus status, List<BatchImageResult> results, String error) {}

    /** Status of a batch job. */
    enum BatchStatus { SUCCEEDED, RUNNING, FAILED }
}
