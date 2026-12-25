package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

@DisplayName("FreeGenerationLimiter")
class FreeGenerationLimiterTest {

    /** A tiny in-memory stand-in for the few Redis operations the limiter uses. */
    private final Map<String, String> store = new HashMap<>();
    private StringRedisTemplate redis;
    private FreeGenerationLimiter limiter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = Mockito.mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = Mockito.mock(ValueOperations.class);
        Mockito.when(redis.opsForValue()).thenReturn(ops);
        Mockito.when(ops.increment(Mockito.anyString())).thenAnswer(inv -> {
            long v = Long.parseLong(store.getOrDefault(inv.getArgument(0), "0")) + 1;
            store.put(inv.getArgument(0), String.valueOf(v));
            return v;
        });
        Mockito.when(ops.decrement(Mockito.anyString())).thenAnswer(inv -> {
            long v = Long.parseLong(store.getOrDefault(inv.getArgument(0), "0")) - 1;
            store.put(inv.getArgument(0), String.valueOf(v));
            return v;
        });
        Mockito.when(ops.setIfAbsent(Mockito.anyString(), Mockito.anyString(), Mockito.any(Duration.class)))
                .thenAnswer(inv -> store.putIfAbsent(inv.getArgument(0), inv.getArgument(1)) == null);
        Mockito.when(ops.get(Mockito.anyString())).thenAnswer(inv -> store.get((String) inv.getArgument(0)));
        Mockito.doAnswer(inv -> store.put(inv.getArgument(0), inv.getArgument(1)))
                .when(ops).set(Mockito.anyString(), Mockito.anyString(), Mockito.any(Duration.class));
        Mockito.when(redis.delete(Mockito.anyString())).thenAnswer(inv -> store.remove((String) inv.getArgument(0)) != null);
        limiter = new FreeGenerationLimiter(redis);
        ReflectionTestUtils.setField(limiter, "dailyCap", 2);
    }

    @Test
    @DisplayName("the daily cap stops further free generations and does not consume a slot when refusing")
    void dailyCap() {
        limiter.acquire("u1", null);
        limiter.acquire("u2", null);

        assertThatThrownBy(() -> limiter.acquire("u3", null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCodes.FREE_GENERATION_LIMIT_REACHED);
        // the refused attempt released its slot, so the counter still equals the cap
        assertThat(store.entrySet().stream().filter(e -> e.getKey().startsWith("free-gen:day:")).findFirst().get().getValue())
                .isEqualTo("2");
    }

    @Test
    @DisplayName("a second account on the same device is refused, the same user retrying is not")
    void perDevice() {
        ReflectionTestUtils.setField(limiter, "dailyCap", 0);
        limiter.acquire("u1", "device-A");

        assertThatCode(() -> limiter.acquire("u1", "device-A")).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.acquire("u2", "device-A"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCodes.FREE_GENERATION_LIMIT_REACHED);
        assertThatCode(() -> limiter.acquire("u3", "device-B")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("releasing gives the device its free generation back (operator rejected the task)")
    void releaseFreesTheDevice() {
        ReflectionTestUtils.setField(limiter, "dailyCap", 0);
        limiter.acquire("u1", "device-A");
        limiter.release("u1");

        assertThatCode(() -> limiter.acquire("u2", "device-A")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a missing device id is allowed; a cap of 0 means unlimited")
    void noDeviceAndUnlimited() {
        ReflectionTestUtils.setField(limiter, "dailyCap", 0);

        for (int i = 0; i < 5; i++) {
            limiter.acquire("u" + i, null);
        }
    }

    @Test
    @DisplayName("Redis failure fails open")
    void failsOpen() {
        Mockito.when(redis.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        assertThatCode(() -> limiter.acquire("u1", "device-A")).doesNotThrowAnyException();
    }
}
