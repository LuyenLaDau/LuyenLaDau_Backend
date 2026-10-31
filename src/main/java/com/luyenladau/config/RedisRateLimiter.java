package com.luyenladau.config;

import com.luyenladau.common.exception.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;

@Service
public class RedisRateLimiter {
    private final StringRedisTemplate redis;
    private final String prefix;
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>("""
        local count = redis.call('INCR', KEYS[1])
        local ttl = redis.call('PTTL', KEYS[1])
        if count == 1 or ttl < 0 then
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            ttl = tonumber(ARGV[2])
        end
        if count > tonumber(ARGV[1]) then return ttl end
        return 0
        """, Long.class);

    public RedisRateLimiter(StringRedisTemplate redis, @Value("${app.rate-limit.prefix:lld:rate:v1:}") String prefix) {
        this.redis = redis; this.prefix = prefix;
    }
    /** Returns remaining milliseconds when blocked, zero when allowed. */
    public long check(String bucket, String identity, int limit, Duration window) {
        if (limit < 1 || window.toMillis() < 1) throw new IllegalArgumentException("Invalid rate limit");
        try {
            Long retry = redis.execute(SCRIPT, List.of(prefix + bucket + ":" + hash(identity)),
                    String.valueOf(limit), String.valueOf(window.toMillis()));
            if (retry == null) throw new AppException(ErrorCode.RATE_LIMIT_UNAVAILABLE);
            return retry;
        } catch (DataAccessException error) {
            // Do not silently switch to a per-instance counter and bypass shared limits.
            throw new AppException(ErrorCode.RATE_LIMIT_UNAVAILABLE);
        }
    }
    private static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }
}
