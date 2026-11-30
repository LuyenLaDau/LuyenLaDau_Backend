package com.luyenladau.domain.admin.service;

import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.admin.entity.AiPolicySettings;
import com.luyenladau.domain.admin.repository.AiPolicyRepository;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.auth.service.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;

@Service @RequiredArgsConstructor
public class AiPolicyService {
    private final AiPolicyRepository settings;
    private final UserRepository users;
    private final CurrentUserService currentUser;
    private final AdminConfirmationService confirmation;
    private final AdminAuditService audit;

    public record SystemAccess(boolean enabled) {}
    public record Access(boolean systemEnabled, boolean userEnabled, boolean allowed, String message) {}

    private AiPolicySettings settings() {
        return settings.findById(1).orElseThrow(() -> new AppException(ErrorCode.AI_ACCESS_UNAVAILABLE));
    }
    @Transactional(readOnly = true)
    public SystemAccess systemAccess() { return new SystemAccess(settings().isEnabled()); }
    @Transactional(readOnly = true)
    public Access currentAccess() { return access(currentUser.requireId()); }
    @Transactional(readOnly = true)
    public Access access(Long owner) {
        var user = users.findById(owner).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        boolean systemEnabled = settings().isEnabled();
        var error = !user.isEnabled() ? ErrorCode.ACCOUNT_DISABLED : !systemEnabled ? ErrorCode.AI_SYSTEM_DISABLED
                : !user.isAiEnabled() ? ErrorCode.USER_AI_DISABLED : null;
        return new Access(systemEnabled, user.isAiEnabled(), error == null, error == null ? "" : error.getMessage());
    }
    @Transactional(readOnly = true)
    public void requireCurrentAccess() {
        Long id = currentUser.requireId();
        if (!settings().isEnabled()) throw new AppException(ErrorCode.AI_SYSTEM_DISABLED);
        if (!users.findById(id).orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED)).isAiEnabled())
            throw new AppException(ErrorCode.USER_AI_DISABLED);
    }
    @Transactional(readOnly = true)
    public void requireSystemAccess() {
        if (!settings().isEnabled()) throw new AppException(ErrorCode.AI_SYSTEM_DISABLED);
    }
    private User confirmActor(String password, String googleToken) {
        Long id = currentUser.requireId();
        var actor = users.lockActiveAdministrators().stream()
                .filter(user -> user.getId().equals(id) && user.isEnabled() && user.getRole() == Role.ADMIN)
                .findFirst().orElseThrow(() -> new AppException(ErrorCode.ACCESS_DENIED));
        confirmation.verify(actor, password, googleToken);
        return actor;
    }
    @Transactional
    public SystemAccess setSystemEnabled(boolean enabled, String password, String googleToken) {
        confirmActor(password, googleToken);
        var policy = settings.lockSettings().orElseThrow(() -> new AppException(ErrorCode.AI_ACCESS_UNAVAILABLE));
        if (policy.isEnabled() != enabled) {
            var before = Map.of("enabled", policy.isEnabled());
            policy.setEnabled(enabled); settings.save(policy);
            audit.record(enabled ? "AI_ENABLED" : "AI_DISABLED", "AI_SYSTEM", 1, before, Map.of("enabled", enabled));
        }
        return new SystemAccess(policy.isEnabled());
    }
    @Transactional
    public void setUserEnabled(Long id, boolean enabled, String password, String googleToken) {
        confirmActor(password, googleToken);
        var user = users.findLockedById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        if (user.getRole() == Role.ADMIN) throw new AppException(ErrorCode.ADMIN_ACCOUNT_PROTECTED);
        if (user.isAiEnabled() != enabled) {
            var before = Map.of("aiEnabled", user.isAiEnabled());
            user.setAiEnabled(enabled); users.save(user);
            audit.record(enabled ? "USER_AI_ENABLED" : "USER_AI_DISABLED", "USER", id, before, Map.of("aiEnabled", enabled));
        }
    }
}
