package com.luyenladau.domain.codeexecution.service;

import com.luyenladau.common.dto.request.codeexecution.SubmissionRequest;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.codeexecution.engine.ExecutionEngine;
import com.luyenladau.domain.codeexecution.entity.Submission;
import com.luyenladau.domain.codeexecution.mapper.SubmissionMapper;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubmissionServiceImpl implements SubmissionService {

    private final SubmissionRepository submissionRepository;
    private final ExecutionEngine executionEngine;

    @Override
    @Transactional
    public SubmissionResponse createSubmission(SubmissionRequest request, Long userId, String clientIp) {
        if (userId == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        // 1. Validate & resolve language
        SupportedLanguage language;
        try {
            language = SupportedLanguage.fromName(request.getLanguage());
        } catch (IllegalArgumentException e) {
            throw new AppException(ErrorCode.UNSUPPORTED_LANGUAGE);
        }

        // 2. Clamp time limit to allowed range [1, 30]
        int timeLimit = request.getTimeLimitSeconds() != null
                ? Math.max(1, Math.min(30, request.getTimeLimitSeconds()))
                : 10;

        // 3. Persist submission as PENDING
        Submission submission = Submission.builder()
                .userId(userId)
                .language(language)
                .code(request.getCode())
                .stdin(request.getStdin())
                .timeLimitSeconds(timeLimit)
                .status(SubmissionStatus.PENDING)
                .clientIp(clientIp)
                .build();

        submission = submissionRepository.save(submission);
        log.info("Submission created: id={}, language={}, userId={}, ip={}",
                submission.getId(), language.getName(), userId, clientIp);

        // 4. Execute synchronously (Phase 2 — will be replaced by queue in Phase 4)
        executeAndUpdateSubmission(submission);

        return SubmissionMapper.toDetailResponse(submission);
    }

    @Override
    @Transactional(readOnly = true)
    public SubmissionResponse getSubmission(String submissionId, Long userId) {
        if (userId == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        Submission submission = submissionRepository.findByIdAndUserId(submissionId, userId)
                .orElseThrow(() -> new AppException(ErrorCode.SUBMISSION_NOT_FOUND));

        return SubmissionMapper.toDetailResponse(submission);
    }

    /**
     * Run the code and update the submission entity with results.
     * This method will be extracted into the async worker in Phase 4.
     */
    private void executeAndUpdateSubmission(Submission submission) {
        try {
            submission.setStatus(SubmissionStatus.RUNNING);
            submissionRepository.save(submission);

            ExecutionResult result = executionEngine.execute(
                    submission.getLanguage(),
                    submission.getCode(),
                    submission.getStdin(),
                    submission.getTimeLimitSeconds()
            );

            submission.setStatus(result.getStatus());
            submission.setStdout(result.getStdout());
            submission.setStderr(result.getStderr());
            submission.setExitCode(result.getExitCode());
            submission.setExecutionTimeMs(result.getExecutionTimeMs());
            submission.setErrorMessage(result.getErrorMessage());

            log.info("Submission executed: id={}, status={}, timeMs={}",
                    submission.getId(), result.getStatus(), result.getExecutionTimeMs());

        } catch (Exception e) {
            log.error("Execution failed for submission {}: {}", submission.getId(), e.getMessage(), e);
            submission.setStatus(SubmissionStatus.ERROR);
            submission.setErrorMessage("Execution service unavailable. Please try again.");
        }

        submissionRepository.save(submission);
    }
}
