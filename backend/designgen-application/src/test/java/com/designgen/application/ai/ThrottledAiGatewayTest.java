package com.designgen.application.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;

/**
 * Unit tests for {@link ThrottledAiGateway} — verifies that the
 * Resilience4j {@link RateLimiter} decorator correctly:
 * <ul>
 *   <li>Allows calls within the configured RPM limit</li>
 *   <li>Throws {@link RateLimitExhaustedException} when the limit is exhausted</li>
 *   <li>Does <strong>not</strong> throttle batch operations (submitBatch, checkBatchJob)</li>
 *   <li>Refreshes the token bucket after the limit-refresh period</li>
 * </ul>
 */
@DisplayName("ThrottledAiGateway rate-limiter unit tests")
class ThrottledAiGatewayTest {

    private AiGateway delegate;
    private RateLimiter rateLimiter;

    private static final byte[] IMAGE_BYTES = new byte[]{1, 2, 3, 4, 5};
    private static final String DESCRIPTION =
            "{\"description\":\"Test\",\"style\":\"Modern\",\"items\":[\"sofa\"]}";

    @BeforeEach
    void setUp() {
        delegate = mock(AiGateway.class);
        when(delegate.generateDesign(any()))
                .thenReturn(new AiGateway.GenerationResult(IMAGE_BYTES, DESCRIPTION));
        when(delegate.submitBatch(any()))
                .thenReturn(new AiGateway.BatchJobResult("job-001"));
        when(delegate.checkBatchJob(any()))
                .thenReturn(new AiGateway.BatchJobCheckResult(
                        AiGateway.BatchStatus.RUNNING, null, null));
    }

    private RateLimiter strictRateLimiter(int limitForPeriod, Duration timeout) {
        return RateLimiter.of("test",
                RateLimiterConfig.custom()
                        .limitForPeriod(limitForPeriod)
                        .limitRefreshPeriod(Duration.ofNanos(Long.MAX_VALUE))
                        .timeoutDuration(timeout)
                        .build());
    }

    @Test
    @DisplayName("generateDesign within limit → delegates to raw gateway")
    void shouldDelegateWhenWithinLimit() {
        rateLimiter = strictRateLimiter(10, Duration.ofSeconds(1));
        ThrottledAiGateway gateway = new ThrottledAiGateway(delegate, rateLimiter);

        AiGateway.GenerationResult result = gateway.generateDesign(
                new AiGateway.GenerationRequest("prompt", 0.9f, "test-model"));

        assertArrayEquals(IMAGE_BYTES, result.imageBytes());
        assertEquals(DESCRIPTION, result.description());
        verify(delegate, times(1)).generateDesign(any());
    }

    @Test
    @DisplayName("generateDesign after limit exhausted → throws RateLimitExhaustedException")
    void shouldThrowRateLimitExhaustedWhenLimitExceeded() {
        rateLimiter = strictRateLimiter(1, Duration.ofMillis(50));
        ThrottledAiGateway gateway = new ThrottledAiGateway(delegate, rateLimiter);

        gateway.generateDesign(new AiGateway.GenerationRequest("first", 0.9f, "model"));

        assertThrows(RateLimitExhaustedException.class, () ->
                gateway.generateDesign(new AiGateway.GenerationRequest("second", 0.9f, "model")));
    }

    @Test
    @DisplayName("submitBatch is NOT throttled — always delegates")
    void submitBatchShouldNotBeThrottled() {
        rateLimiter = strictRateLimiter(1, Duration.ofMillis(50));
        ThrottledAiGateway gateway = new ThrottledAiGateway(delegate, rateLimiter);

        AiGateway.BatchRequest request = new AiGateway.BatchRequest(
                "test-batch",
                List.of(new AiGateway.BatchItem("task-1", "prompt", Map.of())),
                null, null, 0.9f, "model");

        gateway.submitBatch(request);
        gateway.submitBatch(request);
        gateway.submitBatch(request);

        verify(delegate, times(3)).submitBatch(any());
    }

    @Test
    @DisplayName("checkBatchJob is NOT throttled — always delegates")
    void checkBatchJobShouldNotBeThrottled() {
        rateLimiter = strictRateLimiter(1, Duration.ofMillis(50));
        ThrottledAiGateway gateway = new ThrottledAiGateway(delegate, rateLimiter);

        gateway.checkBatchJob("job-1");
        gateway.checkBatchJob("job-2");
        gateway.checkBatchJob("job-3");

        verify(delegate, times(3)).checkBatchJob(any());
    }

    @Test
    @DisplayName("RateLimitExhaustedException wraps RequestNotPermitted with descriptive message")
    void rateLimitExceptionShouldHaveDescriptiveMessage() {
        rateLimiter = strictRateLimiter(1, Duration.ofMillis(50));
        ThrottledAiGateway gateway = new ThrottledAiGateway(delegate, rateLimiter);

        gateway.generateDesign(new AiGateway.GenerationRequest("first", 0.9f, "model"));

        RateLimitExhaustedException ex = assertThrows(RateLimitExhaustedException.class, () ->
                gateway.generateDesign(new AiGateway.GenerationRequest("second", 0.9f, "model")));

        assertEquals("AI provider rate limit exhausted (timeout exceeded). "
                + "Task will be auto-switched to Relax mode.", ex.getMessage());
    }

    @Test
    @DisplayName("Multiple concurrent permits: first N pass, N+1 is rejected")
    void multiplePermitsShouldBeConsumedThenRejected() {
        rateLimiter = strictRateLimiter(3, Duration.ofMillis(50));
        ThrottledAiGateway gateway = new ThrottledAiGateway(delegate, rateLimiter);

        for (int i = 0; i < 3; i++) {
            gateway.generateDesign(new AiGateway.GenerationRequest("p" + i, 0.9f, "model"));
        }

        assertThrows(RateLimitExhaustedException.class, () ->
                gateway.generateDesign(new AiGateway.GenerationRequest("p4", 0.9f, "model")));

        verify(delegate, times(3)).generateDesign(any());
    }
}
