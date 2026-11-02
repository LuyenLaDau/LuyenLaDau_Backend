package com.luyenladau.domain.auth.service;

import com.luyenladau.common.dto.resposne.auth.AdminUserResponse;
import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.*;
import com.luyenladau.domain.admin.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service @RequiredArgsConstructor
public class AdminUserService {
    private final UserRepository users;
    private final AccountEmailJobRepository emailJobs;
    private final RefreshTokenService refreshTokens;
    private final AdminConfirmationService confirmation;
    private final AdminAuditService audit;

    public record Statistics(long total, long active, long suspended, long administrators, long verified, long awaitingVerification) {}
    @Transactional(readOnly = true)
    public Statistics statistics() {
        return new Statistics(users.count(), users.countByEnabled(true), users.countByEnabled(false),
                users.countByRoleAndEnabled(Role.ADMIN, true), users.countByEmailVerified(true), users.countByRegistrationPending(true));
    }
    @Transactional(readOnly = true)
    public Page<AdminUserResponse> getUsers(String keyword, String role, int page, int size) { return getUsers(keyword, role, null, page, size); }
    @Transactional(readOnly = true)
    public Page<AdminUserResponse> getUsers(String keyword, String role, Boolean enabled, int page, int size) {
        if (page < 0 || size < 1 || size > 48 || (keyword != null && keyword.length() > 200)) throw new AppException(ErrorCode.INVALID_REQUEST);
        Role parsed = null;
        if (role != null && !role.isBlank()) {
            try { parsed = Role.valueOf(role.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException invalid) { throw new AppException(ErrorCode.INVALID_REQUEST); }
        }
        return users.searchAdminUsers(keyword == null || keyword.isBlank() ? null : keyword.trim(), parsed, enabled,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"))).map(this::response);
    }
    @Transactional(readOnly = true)
    public AdminUserResponse getUserById(Long id) { return response(users.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND))); }

    private User actor(List<User> administrators, String email) {
        // Recheck actor after locking active administrators in a consistent ID order.
        return administrators.stream().filter(user -> user.getEmail().equals(email) && user.isEnabled() && user.getRole() == Role.ADMIN)
                .findFirst().orElseThrow(() -> new AppException(ErrorCode.ACCESS_DENIED));
    }
    @Transactional
    public AdminUserResponse updateUserRole(Long id, String role, String email, String password, String googleToken) {
        Role requested;
        try { requested = Role.valueOf(role); } catch (RuntimeException invalid) { throw new AppException(ErrorCode.INVALID_REQUEST); }
        var administrators = users.lockActiveAdministrators();
        var actor = actor(administrators, email);
        if (actor.getId().equals(id)) throw new AppException(ErrorCode.CANNOT_CHANGE_OWN_ROLE);
        confirmation.verify(actor, password, googleToken);
        var target = users.findLockedById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        if (target.getRole() == requested) return response(target);
        if (target.isEnabled() && target.getRole() == Role.ADMIN && requested != Role.ADMIN && administrators.size() <= 1)
            throw new AppException(ErrorCode.LAST_ADMIN_REQUIRED);
        var before = snapshot(target);
        target.setRole(requested); revoke(target); users.save(target);
        audit.record("USER_ROLE_CHANGED", "USER", id, before, snapshot(target));
        return response(target);
    }
    @Transactional
    public AdminUserResponse setEnabled(Long id, boolean enabled, String reason, String email, String password, String googleToken) {
        if (!enabled && (reason == null || reason.isBlank() || reason.length() > 500)) throw new AppException(ErrorCode.INVALID_REQUEST);
        var administrators = users.lockActiveAdministrators();
        var actor = actor(administrators, email);
        if (actor.getId().equals(id)) throw new AppException(ErrorCode.CANNOT_DELETE_SELF);
        confirmation.verify(actor, password, googleToken);
        var target = users.findLockedById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        if (target.isEnabled() == enabled) return response(target);
        if (!enabled && target.getRole() == Role.ADMIN && administrators.size() <= 1) throw new AppException(ErrorCode.LAST_ADMIN_REQUIRED);
        var before = snapshot(target);
        target.setEnabled(enabled); target.setDisabledAt(enabled ? null : Instant.now()); target.setDisabledReason(enabled ? null : reason.trim());
        revoke(target);
        if (!enabled) {
            emailJobs.deleteByUserId(id);
            target.setPasswordResetHash(null); target.setPasswordResetNonce(null); target.setPasswordResetExpiresAt(null);
            target.setEmailVerificationHash(null); target.setEmailVerificationNonce(null); target.setEmailVerificationExpiresAt(null);
        }
        users.save(target);
        audit.record(enabled ? "USER_REACTIVATED" : "USER_SUSPENDED", "USER", id, before, snapshot(target));
        return response(target);
    }
    private void revoke(User user) {
        user.setSessionVersion((user.getSessionVersion() == null ? 0 : user.getSessionVersion()) + 1);
        refreshTokens.deleteByUser(user);
    }
    private Map<String, Object> snapshot(User user) {
        var result = new LinkedHashMap<String, Object>();
        result.put("role", user.getRole().name()); result.put("enabled", user.isEnabled()); result.put("reason", user.getDisabledReason());
        return result;
    }
    private AdminUserResponse response(User user) {
        return AdminUserResponse.builder().id(user.getId()).username(user.getUsername()).email(user.getEmail()).avatarUrl(user.getAvatarUrl())
                .role(user.getRole().name()).authProvider(user.getAuthProvider().name()).enabled(user.isEnabled()).emailVerified(user.isEmailVerified())
                .registrationPending(user.isRegistrationPending()).disabledAt(user.getDisabledAt()).disabledReason(user.getDisabledReason())
                .lastLoginAt(user.getLastLoginAt()).createdAt(user.getCreatedAt()).updatedAt(user.getUpdatedAt()).build();
    }
}
