package com.luyenladau.domain.codeexecution.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.codeexecution.RunCodeRequest;
import com.luyenladau.common.dto.request.codeexecution.SubmitCodeRequest;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.common.dto.resposne.codeexecution.TestCaseResult;
import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.common.enums.Verdict;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.codeexecution.engine.ExecutionEngine;
import com.luyenladau.domain.codeexecution.entity.Problem;
import com.luyenladau.domain.codeexecution.entity.Submission;
import com.luyenladau.domain.codeexecution.entity.TestCase;
import com.luyenladau.domain.codeexecution.mapper.SubmissionMapper;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import com.luyenladau.domain.codeexecution.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * JudgeService — handles "Run" (sandbox) and "Submit" (judge against test cases).
 *
 * Run:   Execute code with custom stdin, return stdout/stderr. No judging.
 * Submit: Execute code against ALL test cases, compare output, assign verdict.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class JudgeService {

    private final ExecutionEngine executionEngine;
    private final SubmissionRepository submissionRepository;
    private final TestCaseRepository testCaseRepository;
    private final ProblemService problemService;
    private final ObjectMapper objectMapper;

    /**
     * Run code in sandbox mode — no test case comparison.
     * Returns stdout/stderr for the user's custom input.
     */
    @Transactional
    public SubmissionResponse runCode(RunCodeRequest request, Long userId, String clientIp) {
        if (userId == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        Problem problem = problemService.getProblemEntity(request.getProblemId());
        SupportedLanguage language = resolveLanguage(request.getLanguage(), problem);

        // Create submission record (type: RUN, no verdict)
        Submission submission = Submission.builder()
                .userId(userId)
                .problemId(problem.getId())
                .language(language)
                .code(request.getCode())
                .stdin(request.getStdin() != null ? request.getStdin() : "")
                .timeLimitSeconds(problem.getTimeLimitSeconds())
                .status(SubmissionStatus.PENDING)
                .clientIp(clientIp)
                .build();
        submission = submissionRepository.save(submission);

        // Execute code
        try {
            submission.setStatus(SubmissionStatus.RUNNING);
            submissionRepository.save(submission);

            ExecutionResult result = executionEngine.execute(
                    language,
                    request.getCode(),
                    request.getStdin() != null ? request.getStdin() : "",
                    problem.getTimeLimitSeconds()
            );

            submission.setStatus(result.getStatus());
            submission.setStdout(result.getStdout());
            submission.setStderr(result.getStderr());
            submission.setExitCode(result.getExitCode());
            submission.setExecutionTimeMs(result.getExecutionTimeMs());
            submission.setErrorMessage(result.getErrorMessage());

        } catch (Exception e) {
            log.error("Run failed for submission {}: {}", submission.getId(), e.getMessage());
            submission.setStatus(SubmissionStatus.ERROR);
            submission.setErrorMessage("Execution service unavailable. Please try again.");
        }

        submissionRepository.save(submission);
        return SubmissionMapper.toDetailResponse(submission);
    }

    /**
     * Submit code for judging — runs against ALL test cases, assigns verdict.
     */
    @Transactional
    public SubmissionResponse submitCode(SubmitCodeRequest request, Long userId, String clientIp) {
        if (userId == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        Problem problem = problemService.getProblemEntity(request.getProblemId());
        final SupportedLanguage language = resolveLanguage(request.getLanguage(), problem);

        // Get ALL test cases (visible + hidden) for judging
        List<TestCase> testCases = testCaseRepository
                .findByProblemIdOrderByOrderIndexAsc(problem.getId());

        if (testCases.isEmpty()) {
            throw new AppException(ErrorCode.NO_TEST_CASES);
        }

        // Create submission record
        Submission submission = Submission.builder()
                .userId(userId)
                .problemId(problem.getId())
                .language(language)
                .code(request.getCode())
                .timeLimitSeconds(problem.getTimeLimitSeconds())
                .status(SubmissionStatus.RUNNING)
                .clientIp(clientIp)
                .totalTests(testCases.size())
                .build();
        submission = submissionRepository.save(submission);

        // Judge each test case
        List<TestCaseResult> results = new ArrayList<>();
        int passed = 0;
        Verdict finalVerdict = Verdict.ACCEPTED;
        long totalExecutionTime = 0;

        for (TestCase tc : testCases) {
            try {
                ExecutionResult execResult = executionEngine.execute(
                        language,
                        request.getCode(),
                        tc.getInput(),
                        problem.getTimeLimitSeconds()
                );

                totalExecutionTime += (execResult.getExecutionTimeMs() != null ? execResult.getExecutionTimeMs() : 0);

                // Check verdict for this test case
                boolean testPassed = false;
                Verdict testVerdict;

                if (execResult.isSystemError() || execResult.getStatus() == null ||
                        execResult.getStatus() == SubmissionStatus.PENDING ||
                        execResult.getStatus() == SubmissionStatus.RUNNING) {
                    testVerdict = Verdict.SYSTEM_ERROR;
                } else if (execResult.getStatus() == SubmissionStatus.TIMEOUT) {
                    testVerdict = Verdict.TIME_LIMIT_EXCEEDED;
                } else if (execResult.getStatus() == SubmissionStatus.COMPILE_ERROR) {
                    testVerdict = Verdict.COMPILE_ERROR;
                } else if (execResult.getStatus() == SubmissionStatus.ERROR ||
                           (execResult.getExitCode() != null && execResult.getExitCode() != 0)) {
                    // Distinguish compile error vs runtime error using language type:
                    // For compiled languages (Java, C++, Go) a non-zero exit with no stdout
                    // and compilation-related keywords in stderr indicates compile error.
                    if (!execResult.isRuntimeError() && isLikelyCompileError(language, execResult)) {
                        testVerdict = Verdict.COMPILE_ERROR;
                    } else {
                        testVerdict = Verdict.RUNTIME_ERROR;
                    }
                } else {
                    // Compare output
                    String actualOutput = normalizeOutput(execResult.getStdout());
                    String expectedOutput = normalizeOutput(tc.getExpectedOutput());
                    testPassed = actualOutput.equals(expectedOutput);
                    testVerdict = testPassed ? Verdict.ACCEPTED : Verdict.WRONG_ANSWER;
                }

                if (testPassed) passed++;
                if (testVerdict == Verdict.SYSTEM_ERROR || (!testPassed && finalVerdict == Verdict.ACCEPTED)) {
                    finalVerdict = testVerdict;
                }

                results.add(TestCaseResult.builder()
                        .testCaseId(tc.getId())
                        .orderIndex(tc.getOrderIndex())
                        .passed(testPassed)
                        .verdict(testVerdict.name())
                        .input(Boolean.TRUE.equals(tc.getIsHidden()) ? "[Hidden]" : tc.getInput())
                        .expectedOutput(Boolean.TRUE.equals(tc.getIsHidden()) ? "[Hidden]" : tc.getExpectedOutput())
                        .actualOutput(Boolean.TRUE.equals(tc.getIsHidden()) ? "[Hidden]" : (execResult.getStdout() != null ? execResult.getStdout().trim() : ""))
                        .executionTimeMs(execResult.getExecutionTimeMs())
                        .errorMessage(testErrorMessage(tc, execResult, testVerdict))
                        .build());

            } catch (Exception e) {
                log.error("Test case {} execution failed: {}", tc.getId(), e.getMessage());
                finalVerdict = Verdict.SYSTEM_ERROR;
                results.add(TestCaseResult.builder()
                        .testCaseId(tc.getId())
                        .orderIndex(tc.getOrderIndex())
                        .passed(false)
                        .verdict(Verdict.SYSTEM_ERROR.name())
                        .input(Boolean.TRUE.equals(tc.getIsHidden()) ? "[Hidden]" : tc.getInput())
                        .expectedOutput(Boolean.TRUE.equals(tc.getIsHidden()) ? "[Hidden]" : tc.getExpectedOutput())
                        .actualOutput("")
                        .errorMessage("Execution service unavailable. Please try again.")
                        .build());
            }
        }

        // Update submission with results
        submission.setStatus(finalVerdict == Verdict.SYSTEM_ERROR ? SubmissionStatus.ERROR : SubmissionStatus.SUCCESS);
        submission.setVerdict(finalVerdict);
        submission.setTestsPassed(passed);
        submission.setTotalTests(testCases.size());
        submission.setExecutionTimeMs(totalExecutionTime);

        try {
            submission.setTestResults(objectMapper.writeValueAsString(results));
        } catch (Exception e) {
            log.warn("Failed to serialize test results: {}", e.getMessage());
        }

        submissionRepository.save(submission);
        log.info("Submit judged: id={}, verdict={}, passed={}/{}",
                submission.getId(), finalVerdict, passed, testCases.size());

        // Build response with parsed results
        SubmissionResponse response = SubmissionMapper.toDetailResponse(submission);
        response.setTestCaseResults(results);
        return response;
    }

    /**
     * Get submission history for a problem by current user.
     */
    @Transactional(readOnly = true)
    public List<SubmissionResponse> getSubmissionHistory(Long problemId, Long userId) {
        if (userId == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        return submissionRepository.findByProblemIdAndUserIdAndVerdictIsNotNullOrderByCreatedAtDesc(problemId, userId)
                .stream()
                .map(SubmissionMapper::toSummaryResponse)
                .toList();
    }

    // ── Helpers ──────────────────────────────────────────────

    private String testErrorMessage(TestCase testCase, ExecutionResult result, Verdict verdict) {
        if (verdict == Verdict.SYSTEM_ERROR) {
            return "Execution service unavailable. Please try again.";
        }
        if (Boolean.TRUE.equals(testCase.getIsHidden())) return null;
        if (result.getErrorMessage() != null) return result.getErrorMessage();
        return verdict == Verdict.COMPILE_ERROR || verdict == Verdict.RUNTIME_ERROR ? result.getStderr() : null;
    }

    private SupportedLanguage resolveLanguage(String langName, Problem problem) {
        SupportedLanguage language;
        try {
            language = SupportedLanguage.fromName(langName);
        } catch (IllegalArgumentException e) {
            throw new AppException(ErrorCode.UNSUPPORTED_LANGUAGE);
        }
        if (problem.getBoilerplateCode() != null) {
            try {
                var languages = objectMapper.readTree(problem.getBoilerplateCode());
                if (languages != null && languages.isObject() && languages.hasNonNull(language.getName())) {
                    return language;
                }
            } catch (com.fasterxml.jackson.core.JsonProcessingException error) {
                log.warn("Invalid language configuration for problem {}", problem.getId());
            }
        }
        throw new AppException(ErrorCode.UNSUPPORTED_LANGUAGE);
    }

    /**
     * Normalize output for comparison: trim whitespace, normalize line endings.
     */
    private String normalizeOutput(String output) {
        if (output == null) return "";
        return output.trim().replaceAll("\\r\\n", "\n").replaceAll("\\r", "\n");
    }

    /**
     * Heuristic to distinguish compile errors from runtime errors.
     * For compiled languages (Java, C++, Go), checks for compilation-related
     * keywords in stderr. For interpreted languages (Python, JS), errors are
     * always runtime errors since there's no separate compilation step.
     */
    private boolean isLikelyCompileError(SupportedLanguage language, ExecutionResult result) {
        // Interpreted languages don't have compile errors in the traditional sense
        if (language == SupportedLanguage.PYTHON || language == SupportedLanguage.JAVASCRIPT) {
            return false;
        }

        String stderr = result.getStderr();
        if (stderr == null || stderr.isBlank()) {
            return false;
        }

        String lowerStderr = stderr.toLowerCase();

        // Java compile errors
        if (language == SupportedLanguage.JAVA) {
            return lowerStderr.contains("error:") &&
                   (lowerStderr.contains("cannot find symbol") ||
                    lowerStderr.contains("class, interface, or enum expected") ||
                    lowerStderr.contains("reached end of file while parsing") ||
                    lowerStderr.contains("illegal start") ||
                    lowerStderr.contains("';' expected") ||
                    lowerStderr.contains(".java:"));
        }

        // C++ compile errors
        if (language == SupportedLanguage.CPP) {
            return lowerStderr.contains("error:") &&
                   (lowerStderr.contains("#include") ||
                    lowerStderr.contains("undeclared") ||
                    lowerStderr.contains("expected") ||
                    lowerStderr.contains("no matching function") ||
                    lowerStderr.contains(".cpp:"));
        }

        // Go compile errors
        if (language == SupportedLanguage.GO) {
            return lowerStderr.contains("syntax error") ||
                   lowerStderr.contains("undefined:") ||
                   lowerStderr.contains("cannot refer to unexported") ||
                   lowerStderr.contains(".go:");
        }

        return false;
    }
}
