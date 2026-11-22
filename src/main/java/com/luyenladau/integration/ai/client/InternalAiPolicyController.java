package com.luyenladau.integration.ai.client;

import com.luyenladau.common.exception.*;
import com.luyenladau.domain.admin.service.AiPolicyService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
public class InternalAiPolicyController {
    private final AiPolicyService policy;
    private final String secret;
    public InternalAiPolicyController(AiPolicyService policy, @Value("${ai.service.api-key}") String secret) {
        this.policy = policy; this.secret = secret;
    }
    @GetMapping("/internal/ai-access/{owner}")
    public Map<String, Boolean> access(@PathVariable Long owner, @RequestHeader(value="X-Internal-API-Key", defaultValue="") String supplied) {
        if (secret == null || secret.isBlank() || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        return Map.of("allowed", policy.access(owner).allowed());
    }
}
