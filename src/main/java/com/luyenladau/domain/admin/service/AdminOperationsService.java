package com.luyenladau.domain.admin.service;

import com.luyenladau.common.exception.*;
import com.luyenladau.common.enums.Role;
import com.luyenladau.domain.auth.repository.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.evaluation.repository.CvEvaluationRepository;
import com.luyenladau.domain.interview.repository.InterviewSessionRepository;
import com.luyenladau.domain.codeexecution.repository.*;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;

@Service @RequiredArgsConstructor
public class AdminOperationsService {
    private final AdminUserService userAdministration;
    private final UserRepository users;
    private final CurrentUserService currentUser;
    private final CvEvaluationRepository evaluations;
    private final InterviewSessionRepository interviews;
    private final SubmissionRepository submissions;
    private final ProblemRepository problems;
    private final QuestionBankRepository questions;
    private final AccountEmailJobRepository mailJobs;
    private final AccountMailService mail;
    private final AccountService accounts;
    private final AdminConfirmationService confirmation;
    private final AdminAuditService audit;

    public record Overview(AdminUserService.Statistics users, long cvEvaluations, long interviews, long submissions,
            long problems, long questions, long mailPending, long mailFailed, boolean mailConfigured) {}
    @Transactional(readOnly = true)
    public Overview overview() { return new Overview(userAdministration.statistics(), evaluations.count(), interviews.count(), submissions.count(),
            problems.countByDeletedAtIsNull(), questions.count(), mailJobs.countByFailed(false), mailJobs.countByFailed(true), mail.ready()); }

    @Transactional
    public void retryMail(Long id, String password, String googleToken) {
        Long actorId = currentUser.requireId();
        var administrators = users.lockActiveAdministrators();
        var actor = administrators.stream().filter(user -> user.getId().equals(actorId) && user.isEnabled() && user.getRole() == Role.ADMIN)
                .findFirst().orElseThrow(() -> new AppException(ErrorCode.ACCESS_DENIED));
        confirmation.verify(actor, password, googleToken);
        var owner = mailJobs.ownerId(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST));
        var user = users.findLockedById(owner).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        var job = mailJobs.findLockedById(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST));
        if (!job.isFailed() || !user.isEnabled()) throw new AppException(ErrorCode.INVALID_REQUEST);
        String previous = job.getRevision();
        if (job.getPurpose() == com.luyenladau.domain.auth.entity.AccountEmailJob.Purpose.RESET_PASSWORD) accounts.requestPasswordReset(user.getEmail());
        else accounts.requestVerification(owner);
        if (java.util.Objects.equals(previous, job.getRevision())) throw new AppException(ErrorCode.AUTH_RATE_LIMITED);
        audit.record("MAIL_RETRIED", "MAIL_JOB", id, Map.of("failed", true), Map.of("failed", false));
    }
}
