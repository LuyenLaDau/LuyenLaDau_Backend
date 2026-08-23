package com.luyenladau.domain.codeexecution.mapper;

import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.domain.codeexecution.entity.Submission;

/**
 * Maps between Submission entity and SubmissionResponse DTO.
 */
public class SubmissionMapper {

    private SubmissionMapper() {
        // Utility class — prevent instantiation
    }

    /**
     * Convert entity to response DTO (full detail view, includes code).
     */
    public static SubmissionResponse toDetailResponse(Submission submission) {
        return SubmissionResponse.builder()
                .id(submission.getId())
                .language(submission.getLanguage().getName())
                .status(submission.getStatus())
                .code(submission.getCode())
                .stdin(submission.getStdin())
                .timeLimitSeconds(submission.getTimeLimitSeconds())
                .stdout(submission.getStdout())
                .stderr(submission.getStderr())
                .exitCode(submission.getExitCode())
                .executionTimeMs(submission.getExecutionTimeMs())
                .errorMessage(submission.getErrorMessage())
                .createdAt(submission.getCreatedAt())
                .updatedAt(submission.getUpdatedAt())
                .build();
    }

    /**
     * Convert entity to response DTO (summary view, excludes code/stdin).
     */
    public static SubmissionResponse toSummaryResponse(Submission submission) {
        return SubmissionResponse.builder()
                .id(submission.getId())
                .language(submission.getLanguage().getName())
                .status(submission.getStatus())
                .stdout(submission.getStdout())
                .stderr(submission.getStderr())
                .exitCode(submission.getExitCode())
                .executionTimeMs(submission.getExecutionTimeMs())
                .errorMessage(submission.getErrorMessage())
                .createdAt(submission.getCreatedAt())
                .updatedAt(submission.getUpdatedAt())
                .build();
    }
}
