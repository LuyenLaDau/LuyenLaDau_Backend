package com.luyenladau.integration.ai.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AiAccessService {
    private final ObjectMapper mapper;
    @Value("${ai.service.api-key}")
    private String secret;


    public Map<String, String> ticket(Long owner, String sessionId, String purpose, Instant expiry) {
        return ticket(owner, sessionId, purpose, expiry, Instant.now());
    }

    public Map<String, String> ticket(Long owner, String sessionId, String purpose, Instant expiry, Instant sessionStartedAt) {
        try {
            var claims = Map.of("owner_id", owner, "session_id", sessionId, "purpose", purpose, "session_started_at", sessionStartedAt.getEpochSecond(),
                    "exp", Math.min(expiry.getEpochSecond(), Instant.now().plusSeconds(7500).getEpochSecond()));
            var encoder = Base64.getUrlEncoder().withoutPadding();
            String body = encoder.encodeToString(mapper.writeValueAsBytes(claims));
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = encoder.encodeToString(mac.doFinal(body.getBytes(StandardCharsets.US_ASCII)));
            return Map.of("token", body + "." + signature);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to create AI access ticket", e);
        }
    }
}
