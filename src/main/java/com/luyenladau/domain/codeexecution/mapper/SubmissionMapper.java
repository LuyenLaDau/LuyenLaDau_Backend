package com.luyenladau.domain.codeexecution.mapper;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.common.dto.resposne.codeexecution.TestCaseResult;
import com.luyenladau.domain.codeexecution.entity.Submission;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.List;

/**
 * Maps between Submission entity and SubmissionResponse DTO.
 */
@Slf4j
public class SubmissionMapper {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    private SubmissionMapper() {
        // Utility class — prevent instantiation
    }

    /**
     * Convert entity to response DTO (full detail view, includes code).
     */
    public static SubmissionResponse toDetailResponse(Submission submission) {
        return SubmissionResponse.builder()
                .id(submission.getId())
                .problemId(submission.getProblemId())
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
                .verdict(submission.getVerdict() != null ? submission.getVerdict().name() : null)
                .testsPassed(submission.getTestsPassed())
                .totalTests(submission.getTotalTests())
                .testCaseResults(parseTestResults(submission.getTestResults()))
                .createdAt(submission.getCreatedAt())
                .updatedAt(submission.getUpdatedAt())
                .build();
    }

    /**
     * Convert entity to response DTO (summary view, excludes code/stdin/testResults).
     */
    public static SubmissionResponse toSummaryResponse(Submission submission) {
        return SubmissionResponse.builder()
                .id(submission.getId())
                .problemId(submission.getProblemId())
                .language(submission.getLanguage().getName())
                .status(submission.getStatus())
                .executionTimeMs(submission.getExecutionTimeMs())
                .verdict(submission.getVerdict() != null ? submission.getVerdict().name() : null)
                .testsPassed(submission.getTestsPassed())
                .totalTests(submission.getTotalTests())
                .createdAt(submission.getCreatedAt())
                .build();
    }

    /**
     * Parse JSON test results string into list of TestCaseResult DTOs.
     */
    private static List<TestCaseResult> parseTestResults(String testResultsJson) {
        if (testResultsJson == null || testResultsJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(testResultsJson, new TypeReference<List<TestCaseResult>>() {});
        } catch (Exception e) {
            log.warn("Failed to parse test results JSON: {}", e.getMessage());
            return Collections.emptyList();
        }
    }
}
