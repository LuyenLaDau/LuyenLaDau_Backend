package com.luyenladau.domain.trial.service;

import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrialGuestService {
    public static final String COOKIE_NAME = "lld_trial_guest";
    public static final long COOKIE_TTL_SECONDS = 180L * 24 * 60 * 60;
    private final JdbcTemplate jdbc;
    private final com.luyenladau.config.RedisRateLimiter limits;
    @Value("${ai.service.api-key}") private String secret;
    @Value("${app.trials.test-mode:false}") private boolean testMode;

    public boolean isTestMode() { return testMode; }

    public record FeatureStatus(String status, UUID resultId) {}
    public record Status(FeatureStatus cvReview, FeatureStatus mockInterview, boolean testMode) {}

    public String issue(String remoteAddress) {
        if (!testMode && limits.check("trial-bootstrap", remoteAddress, 5, java.time.Duration.ofHours(1)) > 0)
            throw new AppException(ErrorCode.AUTH_RATE_LIMITED);
        String payload = UUID.randomUUID() + "." + (Instant.now().getEpochSecond() + COOKIE_TTL_SECONDS);
        return payload + "." + sign(payload);
    }

    public UUID requireGuest(String token) {
        try {
            String[] parts = token == null ? new String[0] : token.split("\\.");
            if (parts.length != 3 || !java.security.MessageDigest.isEqual(
                    sign(parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII), parts[2].getBytes(StandardCharsets.US_ASCII)))
                throw new IllegalArgumentException();
            long expires = Long.parseLong(parts[1]);
            if (expires <= Instant.now().getEpochSecond()) throw new IllegalArgumentException();
            return UUID.fromString(parts[0]);
        } catch (RuntimeException error) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
    }

    public Status status(UUID guestId) {
        return new Status(featureStatus("cv_evaluations", guestId), featureStatus("interview_sessions", guestId), testMode);
    }

    public void admitCv(String ip) { admit("trial-cv", ip, 3, java.time.Duration.ofHours(1), 50, java.time.Duration.ofDays(1)); }
    public void admitStorage(UUID guestId, String ip) {
        if (testMode) return;
        if (limits.check("trial-storage-guest", guestId.toString(), 5, java.time.Duration.ofHours(1)) > 0)
            throw new AppException(ErrorCode.TRIAL_LIMITED);
        admit("trial-storage", ip, 10, java.time.Duration.ofHours(1), 100, java.time.Duration.ofDays(1));
    }
    public void admitInterview(String ip) { admit("trial-interview-start", ip, 3, java.time.Duration.ofHours(1), 50, java.time.Duration.ofDays(1)); }
    public void admitInterviewTurn(String ip) { admit("trial-interview-turn", ip, 12, java.time.Duration.ofHours(1), 300, java.time.Duration.ofDays(1)); }
    public void admitParse(UUID guestId, String ip) {
        if (testMode) return;
        if (limits.check("trial-parse-guest", guestId.toString(), 1, java.time.Duration.ofDays(180)) > 0)
            throw new AppException(ErrorCode.TRIAL_ALREADY_USED);
        admit("trial-parse-ip", ip, 5, java.time.Duration.ofHours(1), 100, java.time.Duration.ofDays(1));
    }
    private void admit(String bucket, String ip, int limit, java.time.Duration window, int globalLimit, java.time.Duration globalWindow) {
        if (testMode) return;
        if (limits.check(bucket + "-ip", ip, limit, window) > 0
                || limits.check(bucket + "-global", "all", globalLimit, globalWindow) > 0)
            throw new AppException(ErrorCode.TRIAL_LIMITED);
    }

    private FeatureStatus featureStatus(String table, UUID guestId) {
        // Table names are fixed internal constants, never request input.
        return jdbc.query("select trial_status, id from " + table + " where owner_guest_id = ?",
                rs -> rs.next() ? new FeatureStatus(rs.getString(1), rs.getObject(2, UUID.class))
                        : new FeatureStatus("AVAILABLE", null), guestId);
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception error) { throw new IllegalStateException("Trial signing is unavailable", error); }
    }
}
