package com.luyenladau.domain.admin.service;

import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.time.Instant;

@Service @RequiredArgsConstructor
public class AdminConfirmationService {
    private final PasswordEncoder passwords;
    private final AuthService auth;

    public void verify(User actor, String currentPassword, String googleIdToken) {
        if (actor.getPassword() != null && currentPassword != null && passwords.matches(currentPassword, actor.getPassword())) return;
        if (actor.getGoogleId() != null && googleIdToken != null && !googleIdToken.isBlank()) {
            var identity = auth.verifiedGoogle(googleIdToken);
            Object issued = identity.get("iat");
            long now = Instant.now().getEpochSecond();
            if (actor.getGoogleId().equals(identity.getSubject()) && issued instanceof Number time
                    && time.longValue() >= now - 300 && time.longValue() <= now + 30) return;
        }
        throw new AppException(ErrorCode.ADMIN_CONFIRMATION_REQUIRED);
    }
}
