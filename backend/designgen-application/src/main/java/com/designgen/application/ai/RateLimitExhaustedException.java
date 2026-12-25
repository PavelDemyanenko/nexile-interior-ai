package com.designgen.application.ai;

/**
 * Thrown when the AI provider rate limit is exhausted and the wait timeout
 * has expired (see {@link ThrottledAiGateway}).
 *
 * <p>Caught by {@link com.designgen.application.service.TaskProcessor} to
 * auto-switch the task from Fast to Relax mode instead of failing it —
 * the task is re-queued for batch processing via
 * {@link com.designgen.application.queue.BatchAggregator}.
 */
public class RateLimitExhaustedException extends RuntimeException {

    public RateLimitExhaustedException(String message) {
        super(message);
    }

    public RateLimitExhaustedException(String message, Throwable cause) {
        super(message, cause);
    }
}
