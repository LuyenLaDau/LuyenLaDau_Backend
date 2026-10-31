package com.luyenladau.domain.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** The server secret and per-issuance nonce prevent offline guessing of a six-digit code. */
@Component
public class PasswordResetOtp {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final byte[] secret;
    public PasswordResetOtp(@Value("${jwt.secret}") String secret) {
        if (secret.isBlank()) throw new IllegalArgumentException("JWT_SECRET is required");
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }
    public String create() { return String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000)); }
    public String hash(Long userId, String nonce, String code) {
        return hashForPurpose("RESET_PASSWORD", userId, nonce, code);
    }
    public String hashForPurpose(String purpose, Long userId, String nonce, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((purpose + ":" + userId + ":" + nonce + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException error) { throw new IllegalStateException(error); }
    }
    public boolean matches(Long userId, String nonce, String code, String expected) {
        return matchesForPurpose("RESET_PASSWORD", userId, nonce, code, expected);
    }
    public boolean matchesForPurpose(String purpose, Long userId, String nonce, String code, String expected) {
        return nonce != null && expected != null && code != null && code.matches("[0-9]{6}")
                && MessageDigest.isEqual(hashForPurpose(purpose, userId, nonce, code).getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }
}
