package com.luyenladau.config;

import com.luyenladau.common.exception.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class RedisRateLimiterTest {
    @Test void connectionFailureRejectsRequestsInsteadOfFallingBackToMemory() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new RedisConnectionFailureException("fixture"));
        var service = new RedisRateLimiter(redis, "test:");
        var error = assertThrows(AppException.class, () -> service.check("auth", "127.0.0.1", 40, Duration.ofMinutes(5)));
        assertEquals(ErrorCode.RATE_LIMIT_UNAVAILABLE, error.getErrorCode());
    }
    @Test void invalidLimitsAreRejectedBeforeRedisIsCalled() {
        var redis = mock(StringRedisTemplate.class); var service = new RedisRateLimiter(redis, "test:");
        assertThrows(IllegalArgumentException.class, () -> service.check("mail", "client", 0, Duration.ofSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> service.check("mail", "client", 1, Duration.ZERO));
        verifyNoInteractions(redis);
    }
}
