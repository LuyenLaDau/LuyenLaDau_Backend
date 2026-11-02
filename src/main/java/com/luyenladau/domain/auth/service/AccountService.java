package com.luyenladau.domain.auth.service;

import com.luyenladau.common.dto.request.auth.*;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import com.luyenladau.common.enums.AuthProvider;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.entity.*;
import com.luyenladau.domain.auth.entity.AccountEmailJob.Purpose;
import com.luyenladau.domain.auth.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;

@Service @RequiredArgsConstructor
public class AccountService {
    private final UserRepository users;
    private final AccountEmailJobRepository jobs;
    private final PasswordEncoder passwords;
    private final RefreshTokenService refreshTokens;
    private final AccountMailService mail;
    private final AuthService auth;
    private final PasswordResetOtp resetOtp;

    @org.springframework.context.event.EventListener
    @Transactional
    public void registered(AuthService.Registered event) {
        requestVerification(event.userId());
    }

    @Transactional(readOnly=true)
    public AuthResponse profile(Long id) {
        var result = auth.profile(users.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND)));
        result.setEmailDeliveryAvailable(mail.ready()); return result;
    }

    @Transactional
    public AuthResponse updateProfile(Long id, AccountRequests.Profile request) {
        User user = auth.locked(id);
        if (!request.username().equalsIgnoreCase(user.getUsername()) && users.existsByUsernameIgnoreCase(request.username())) throw new AppException(ErrorCode.USERNAME_ALREADY_EXISTS);
        user.setUsername(request.username()); users.save(user); return auth.profile(user);
    }

    @Transactional
    public void requestPasswordReset(String email) {
        mail.requireReady();
        var matches = users.findIdsByEmailIgnoreCase(AuthService.normalizeEmail(email));
        if (matches.size() == 1) enqueue(auth.locked(matches.getFirst()), Purpose.RESET_PASSWORD);
    }

    @Transactional
    public void requestPasswordSetup(Long id) { mail.requireReady(); enqueue(auth.locked(id), Purpose.RESET_PASSWORD); }

    @Transactional
    public void requestVerification(Long id) {
        User user = auth.locked(id); if (user.isEmailVerified()) return;
        mail.requireReady(); enqueue(user, Purpose.VERIFY_EMAIL);
    }

    @Transactional
    public void requestVerificationCode(String email) {
        mail.requireReady();
        var matches = users.findIdsByEmailIgnoreCase(AuthService.normalizeEmail(email));
        if (matches.size() == 1) requestVerification(matches.getFirst());
    }

    private void enqueue(User user, Purpose purpose) {
        if (!user.isEnabled()) return;
        if (purpose == Purpose.RESET_PASSWORD && user.getPasswordResetBlockedUntil() != null
                && user.getPasswordResetBlockedUntil().isAfter(Instant.now())) return;
        if (purpose == Purpose.VERIFY_EMAIL && user.getEmailVerificationBlockedUntil() != null
                && user.getEmailVerificationBlockedUntil().isAfter(Instant.now())) return;
        Instant previous = purpose == Purpose.RESET_PASSWORD ? user.getPasswordResetRequestedAt() : user.getEmailVerificationRequestedAt();
        if (previous != null && previous.plusSeconds(60).isAfter(Instant.now())) return;
        if (purpose == Purpose.RESET_PASSWORD) user.setPasswordResetRequestedAt(Instant.now()); else user.setEmailVerificationRequestedAt(Instant.now());
        if (purpose == Purpose.RESET_PASSWORD) {
            if (user.getPasswordResetExpiresAt() != null && !user.getPasswordResetExpiresAt().isAfter(Instant.now()))
                user.setPasswordResetAttempts(0);
            user.setPasswordResetHash(null); user.setPasswordResetNonce(null); user.setPasswordResetExpiresAt(null);
        } else {
            if (user.getEmailVerificationExpiresAt() != null && !user.getEmailVerificationExpiresAt().isAfter(Instant.now()))
                user.setEmailVerificationAttempts(0);
            user.setEmailVerificationHash(null); user.setEmailVerificationNonce(null); user.setEmailVerificationExpiresAt(null);
        }
        var job = jobs.findByUserIdAndPurpose(user.getId(), purpose).orElseGet(AccountEmailJob::new);
        job.setUser(user); job.setPurpose(purpose); job.setAttempts(0); job.setFailed(false);
        job.setLastFailure(null);
        job.setNextAttemptAt(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
        job.setRevision(java.util.UUID.randomUUID().toString()); job.setDispatchedUntil(null);
        users.save(user); jobs.save(job);
    }

    @Transactional(noRollbackFor=InvalidPasswordResetOtpException.class)
    public void resetPassword(AccountRequests.ResetPassword request) {
        var matches = users.findIdsByEmailIgnoreCase(AuthService.normalizeEmail(request.email()));
        if (matches.size() != 1) throw new InvalidPasswordResetOtpException();
        User user = auth.locked(matches.getFirst());
        if (!user.isEnabled()) throw new InvalidPasswordResetOtpException();
        Instant now = Instant.now();
        if ((user.getPasswordResetBlockedUntil() != null && user.getPasswordResetBlockedUntil().isAfter(now))
                || user.getPasswordResetExpiresAt() == null || !user.getPasswordResetExpiresAt().isAfter(now)
                || user.getPasswordResetHash() == null || user.getPasswordResetNonce() == null) throw new InvalidPasswordResetOtpException();
        if (!resetOtp.matches(user.getId(), user.getPasswordResetNonce(), request.otp(), user.getPasswordResetHash())) {
            int attempts = (user.getPasswordResetAttempts() == null ? 0 : user.getPasswordResetAttempts()) + 1;
            user.setPasswordResetAttempts(attempts);
            if (attempts >= 5) {
                user.setPasswordResetBlockedUntil(now.plusSeconds(600));
                clearRecovery(user);
            }
            users.save(user); throw new InvalidPasswordResetOtpException();
        }
        rejectSamePassword(user, request.newPassword());
        user.setPassword(passwords.encode(request.newPassword()));
        user.setAuthProvider(user.getGoogleId() == null ? AuthProvider.LOCAL : AuthProvider.BOTH);
        user.setEmailVerified(true); user.setEmailVerificationHash(null); user.setEmailVerificationExpiresAt(null);
        user.setRegistrationPending(false); user.setEmailVerificationNonce(null);
        user.setEmailVerificationAttempts(0); user.setEmailVerificationBlockedUntil(null);
        user.setPasswordResetAttempts(0); user.setPasswordResetBlockedUntil(null);
        clearRecovery(user); jobs.deleteByUserId(user.getId()); invalidateSessions(user); users.save(user);
    }

    @Transactional(noRollbackFor=InvalidEmailVerificationOtpException.class)
    public void verifyEmail(AccountRequests.EmailOtp request) {
        var matches = users.findIdsByEmailIgnoreCase(AuthService.normalizeEmail(request.email()));
        if (matches.size() != 1) throw new InvalidEmailVerificationOtpException();
        User user = auth.locked(matches.getFirst()); Instant now = Instant.now();
        if (user.isEmailVerified() || (user.getEmailVerificationBlockedUntil() != null && user.getEmailVerificationBlockedUntil().isAfter(now))
                || user.getEmailVerificationExpiresAt() == null || !user.getEmailVerificationExpiresAt().isAfter(now)
                || user.getEmailVerificationHash() == null || user.getEmailVerificationNonce() == null) throw new InvalidEmailVerificationOtpException();
        if (!resetOtp.matchesForPurpose("VERIFY_EMAIL", user.getId(), user.getEmailVerificationNonce(), request.otp(), user.getEmailVerificationHash())) {
            int attempts = (user.getEmailVerificationAttempts() == null ? 0 : user.getEmailVerificationAttempts()) + 1;
            user.setEmailVerificationAttempts(attempts);
            if (attempts >= 5) {
                user.setEmailVerificationBlockedUntil(now.plusSeconds(600));
                user.setEmailVerificationHash(null); user.setEmailVerificationNonce(null); user.setEmailVerificationExpiresAt(null);
                jobs.deleteByUserIdAndPurpose(user.getId(), Purpose.VERIFY_EMAIL);
            }
            users.save(user); throw new InvalidEmailVerificationOtpException();
        }
        user.setEmailVerified(true); user.setRegistrationPending(false);
        user.setEmailVerificationHash(null); user.setEmailVerificationNonce(null); user.setEmailVerificationExpiresAt(null);
        user.setEmailVerificationAttempts(0); user.setEmailVerificationBlockedUntil(null);
        jobs.deleteByUserIdAndPurpose(user.getId(), Purpose.VERIFY_EMAIL); users.save(user);
    }

    @Transactional
    public AuthResponse changePassword(Long id, AccountRequests.ChangePassword request) {
        User user = auth.locked(id);
        if (user.getPassword() != null) requirePassword(user, request.currentPassword());
        rejectSamePassword(user, request.newPassword());
        user.setPassword(passwords.encode(request.newPassword()));
        user.setAuthProvider(user.getGoogleId() == null ? AuthProvider.LOCAL : AuthProvider.BOTH);
        clearRecovery(user); invalidateSessions(user); users.save(user);
        return auth.issueSession(user);
    }

    @Transactional
    public AuthResponse linkGoogle(Long id, GoogleLoginRequest request) {
        User user = auth.locked(id);
        if (user.getPassword() != null) requirePassword(user, request.getCurrentPassword());
        var payload = auth.verifiedGoogle(request.getIdToken());
        if (!AuthService.normalizeEmail(payload.getEmail()).equals(AuthService.normalizeEmail(user.getEmail()))) throw new AppException(ErrorCode.GOOGLE_ACCOUNT_CONFLICT);
        var owner = auth.resolveGoogle(payload.getSubject());
        if (owner.isPresent() && !owner.get().getId().equals(id)) throw new AppException(ErrorCode.GOOGLE_ACCOUNT_CONFLICT);
        if (user.getGoogleId() != null && !user.getGoogleId().equals(payload.getSubject())) throw new AppException(ErrorCode.GOOGLE_ACCOUNT_CONFLICT);
        user.setGoogleId(payload.getSubject()); user.setEmailVerified(true);
        user.setAuthProvider(user.getPassword() == null ? AuthProvider.GOOGLE : AuthProvider.BOTH);
        clearRecovery(user); invalidateSessions(user); users.save(user); return auth.issueSession(user);
    }

    @Transactional
    public AuthResponse unlinkGoogle(Long id, AccountRequests.Password request) {
        User user = auth.locked(id); requirePassword(user, request.currentPassword());
        user.setGoogleId(null); user.setAuthProvider(AuthProvider.LOCAL);
        clearRecovery(user); invalidateSessions(user); users.save(user); return auth.issueSession(user);
    }

    @Transactional
    public void logoutAll(Long id) { User user = auth.locked(id); invalidateSessions(user); users.save(user); }

    private void requirePassword(User user, String password) {
        if (user.getPassword() == null) throw new AppException(ErrorCode.PASSWORD_REQUIRED);
        if (password == null || !passwords.matches(password, user.getPassword())) throw new AppException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
    }
    private void rejectSamePassword(User user, String next) {
        if (user.getPassword() != null && passwords.matches(next, user.getPassword())) throw new AppException(ErrorCode.PASSWORD_UNCHANGED);
    }
    private void clearRecovery(User user) {
        user.setPasswordResetHash(null); user.setPasswordResetExpiresAt(null);
        user.setPasswordResetNonce(null);
        jobs.deleteByUserIdAndPurpose(user.getId(), Purpose.RESET_PASSWORD);
    }
    private void invalidateSessions(User user) {
        user.setSessionVersion((user.getSessionVersion() == null ? 0L : user.getSessionVersion()) + 1);
        refreshTokens.deleteByUser(user);
    }
}
