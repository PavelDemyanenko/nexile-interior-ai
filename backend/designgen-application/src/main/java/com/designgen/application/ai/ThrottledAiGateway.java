package com.designgen.application.ai;

import java.util.List;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import lombok.extern.slf4j.Slf4j;

/**
 * Decorator around {@link AiGateway} that enforces a Token-Bucket rate limit
 * (via Resilience4j {@link RateLimiter}) before forwarding calls to the
 * delegate gateway.
 *
 * <p>When the rate limit is hit, {@link #generateDesign} waits up to the
 * configured timeout for a permit. If no permit becomes available within
 * the timeout, {@link RequestNotPermitted} is thrown — the caller (worker)
 * lets the SQS visibility timeout expire, returning the message to the
 * queue for later reprocessing (or auto-switching to Relax mode, see
 * {@link com.designgen.application.queue.TaskHandler}).
 *
 * <p>Batch operations ({@link #submitBatch}, {@link #checkBatchJob}) are
 * <strong>not</strong> throttled — the Google GenAI Batch API has its own
 * separate, softer rate limits that don't compete with synchronous Fast
 * generation.
 */
@Slf4j
public class ThrottledAiGateway implements AiGateway {

    private final AiGateway delegate;
    private final RateLimiter rateLimiter;

    public ThrottledAiGateway(AiGateway delegate, RateLimiter rateLimiter) {
        this.delegate = delegate;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public GenerationResult generateDesign(GenerationRequest request) {
        log.debug("Acquiring rate-limit permit for generateDesign (prompt length={})",
                request.prompt() != null ? request.prompt().length() : 0);
        try {
            return RateLimiter.decorateSupplier(rateLimiter,
                    () -> delegate.generateDesign(request)).get();
        } catch (RequestNotPermitted e) {
            throw new RateLimitExhaustedException(
                    "AI provider rate limit exhausted (timeout exceeded). "
                            + "Task will be auto-switched to Relax mode.", e);
        }
    }

    @Override
    public BatchJobResult submitBatch(BatchRequest request) {
        return delegate.submitBatch(request);
    }

    @Override
    public BatchJobCheckResult checkBatchJob(String jobName) {
        return delegate.checkBatchJob(jobName);
    }
}
