package com.luyenladau.domain.auth.service;

import com.luyenladau.domain.auth.entity.AccountEmailJob.Purpose;
import com.luyenladau.domain.auth.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;

@Service @RequiredArgsConstructor @Slf4j
public class AccountEmailDelivery {
    private final AccountEmailJobRepository jobs;
    private final UserRepository users;
    private final AccountMailService mail;
    private final PasswordResetOtp resetOtp;

    @Transactional
    public void deliver(Long id, String revision) {
        var owner = jobs.ownerId(id); if (owner.isEmpty()) return;
        var user = users.findLockedById(owner.get()).orElse(null); if (user == null) return;
        var job = jobs.findLockedById(id).orElse(null);
        if (!user.isEnabled()) { if (job != null) jobs.delete(job); return; }
        if (job == null || !java.util.Objects.equals(job.getRevision(), revision) || job.isFailed() || job.getNextAttemptAt().isAfter(Instant.now()) || !mail.ready()) return;
        if (job.getPurpose() == Purpose.VERIFY_EMAIL && user.isEmailVerified()) { jobs.delete(job); return; }
        if (job.getPurpose() == Purpose.RESET_PASSWORD && user.getPasswordResetBlockedUntil() != null
                && user.getPasswordResetBlockedUntil().isAfter(Instant.now())) { jobs.delete(job); return; }
        if (job.getPurpose() == Purpose.VERIFY_EMAIL && user.getEmailVerificationBlockedUntil() != null
                && user.getEmailVerificationBlockedUntil().isAfter(Instant.now())) { jobs.delete(job); return; }
        String token = resetOtp.create();
        try { mail.send(user.getEmail(), job.getPurpose(), token); }
        catch (org.springframework.mail.MailException error) {
            job.setLastFailure(error instanceof org.springframework.mail.MailAuthenticationException ? "SMTP_AUTHENTICATION_FAILED" : "SMTP_DELIVERY_FAILED");
            job.setAttempts(job.getAttempts() + 1); job.setFailed(job.getAttempts() >= 5);
            job.setNextAttemptAt(Instant.now().plusSeconds(30L * job.getAttempts() * job.getAttempts()));
            job.setRevision(java.util.UUID.randomUUID().toString()); job.setDispatchedUntil(null);
            log.warn("Account email job {} failed on attempt {} ({})", id, job.getAttempts(), error.getClass().getSimpleName());
            jobs.save(job); return;
        }
        if (job.getPurpose() == Purpose.RESET_PASSWORD) {
            String nonce = java.util.UUID.randomUUID().toString();
            user.setPasswordResetNonce(nonce); user.setPasswordResetHash(resetOtp.hash(user.getId(), nonce, token));
            user.setPasswordResetExpiresAt(Instant.now().plus(Duration.ofMinutes(10)));
            // Keep incorrect attempts across resends; a resend cannot bypass the guessing limit.
            if (user.getPasswordResetBlockedUntil() != null) {
                user.setPasswordResetAttempts(0); user.setPasswordResetBlockedUntil(null);
            }
        } else {
            String nonce = java.util.UUID.randomUUID().toString();
            user.setEmailVerificationNonce(nonce);
            user.setEmailVerificationHash(resetOtp.hashForPurpose("VERIFY_EMAIL", user.getId(), nonce, token));
            user.setEmailVerificationExpiresAt(Instant.now().plus(Duration.ofMinutes(10)));
            if (user.getEmailVerificationBlockedUntil() != null) {
                user.setEmailVerificationAttempts(0); user.setEmailVerificationBlockedUntil(null);
            }
        }
        users.save(user); jobs.delete(job);
    }
}
