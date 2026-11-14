package com.luyenladau.config;

import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
public class CodeExecutionQuota {
    private static final DefaultRedisScript<Long> ACQUIRE = new DefaultRedisScript<>("""
        local count = redis.call('INCR', KEYS[1])
        if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[3]) end
        local global = redis.call('INCR', KEYS[2])
        if global == 1 then redis.call('PEXPIRE', KEYS[2], ARGV[3]) end
        if count > tonumber(ARGV[1]) or global > tonumber(ARGV[2]) then
            redis.call('DECR', KEYS[1])
            redis.call('DECR', KEYS[2])
            return 0
        end
        return 1
        """, Long.class);
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
        for _, key in ipairs(KEYS) do
            local count = tonumber(redis.call('GET', key) or '0')
            if count > 0 then redis.call('DECR', key) end
        end
        return 0
        """, Long.class);

    private final RedisRateLimiter rateLimiter;
    private final StringRedisTemplate redis;
    private final int requests;
    private final int concurrent;
    private final int globalConcurrent;
    private final Duration window;

    public CodeExecutionQuota(RedisRateLimiter rateLimiter, StringRedisTemplate redis,
            @Value("${app.code-execution.quota.requests:20}") int requests,
            @Value("${app.code-execution.quota.concurrent:2}") int concurrent,
            @Value("${app.code-execution.quota.global-concurrent:16}") int globalConcurrent,
            @Value("${app.code-execution.quota.window:5m}") Duration window) {
        if (requests < 1 || concurrent < 1 || globalConcurrent < 1 || window.isNegative() || window.isZero())
            throw new IllegalArgumentException("Invalid code execution quota");
        this.rateLimiter = rateLimiter;
        this.redis = redis;
        this.requests = requests;
        this.concurrent = concurrent;
        this.globalConcurrent = globalConcurrent;
        this.window = window;
    }

    public Permit acquire(Long userId) {
        if (userId == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        if (rateLimiter.check("code-execution", userId.toString(), requests, window) > 0)
            throw new AppException(ErrorCode.RATE_LIMIT_EXCEEDED);
        List<String> keys = List.of("lld:code-execution:active:" + userId, "lld:code-execution:active:global");
        try {
            Long acquired = redis.execute(ACQUIRE, keys, String.valueOf(concurrent), String.valueOf(globalConcurrent),
                    String.valueOf(Duration.ofMinutes(30).toMillis()));
            if (acquired == null) throw new AppException(ErrorCode.RATE_LIMIT_UNAVAILABLE);
            if (acquired == 0) throw new AppException(ErrorCode.RATE_LIMIT_EXCEEDED);
            return new Permit(keys);
        } catch (DataAccessException error) {
            throw new AppException(ErrorCode.RATE_LIMIT_UNAVAILABLE);
        }
    }

    public final class Permit implements AutoCloseable {
        private final List<String> keys;
        private boolean closed;
        private Permit(List<String> keys) { this.keys = keys; }
        @Override public void close() {
            if (closed) return;
            closed = true;
            try { redis.execute(RELEASE, keys); }
            catch (DataAccessException ignored) { /* The reservation expires if Redis is unavailable. */ }
        }
    }
}
