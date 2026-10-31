package com.luyenladau.domain.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public final class RecoveryTokens {
    private static final SecureRandom RANDOM = new SecureRandom();
    private RecoveryTokens() {}
    public static String create() { byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes); return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    public static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }
}
