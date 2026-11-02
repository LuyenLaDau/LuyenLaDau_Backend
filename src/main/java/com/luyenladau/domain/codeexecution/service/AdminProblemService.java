package com.luyenladau.domain.codeexecution.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.codeexecution.CreateProblemRequest;
import com.luyenladau.common.dto.request.codeexecution.UpdateProblemRequest;
import com.luyenladau.common.dto.resposne.codeexecution.AdminProblemResponse;
import com.luyenladau.common.enums.Difficulty;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.codeexecution.entity.Problem;
import com.luyenladau.domain.codeexecution.entity.TestCase;
import com.luyenladau.domain.codeexecution.repository.ProblemRepository;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import com.luyenladau.domain.codeexecution.config.ExecutionLimits;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminProblemService {

    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final ObjectMapper objectMapper;
    private final ExecutionLimits executionLimits;
    private final com.luyenladau.domain.admin.service.AdminAuditService audit;

    /**
     * Paginated list of problems for admin (includes test case count).
     */
    @Transactional(readOnly = true)
    public Page<AdminProblemResponse> getProblems(String keyword, String difficulty, String category,
                                                   int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new AppException(ErrorCode.INVALID_REQUEST);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "created_at", "id"));

        String difficultyParam = null;
        if (difficulty != null && !difficulty.isBlank()) {
            try {
                difficultyParam = Difficulty.valueOf(difficulty.toUpperCase()).name();
            } catch (IllegalArgumentException ignored) {
                // Invalid → return all
            }
        }
        String categoryParam = (category != null && !category.isBlank()) ? category : null;
        String searchParam = (keyword != null && !keyword.isBlank()) ? keyword : null;

        return problemRepository.findWithFilters(difficultyParam, categoryParam, searchParam, pageable)
                .map(this::toAdminListResponse);
    }

    /**
     * Get full problem detail for admin — includes ALL test cases (hidden included).
     */
    @Transactional(readOnly = true)
    public AdminProblemResponse getProblemById(Long id) {
        Problem problem = problemRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PROBLEM_NOT_FOUND));
        return toAdminDetailResponse(problem);
    }

    /**
     * Create a new problem with test cases.
     */
    @Transactional
    public AdminProblemResponse createProblem(CreateProblemRequest request) {
        validateTimeLimit(request.getTimeLimitSeconds());
        // Validate unique code
        if (problemRepository.findByCode(request.getCode()).isPresent()) {
            throw new AppException(ErrorCode.PROBLEM_CODE_ALREADY_EXISTS);
        }

        // Validate difficulty
        Difficulty difficultyEnum;
        try {
            difficultyEnum = Difficulty.valueOf(request.getDifficulty().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new AppException(ErrorCode.INVALID_DIFFICULTY);
        }

        Problem problem = Problem.builder()
                .status(request.getStatus() == null ? com.luyenladau.common.enums.ContentStatus.DRAFT : com.luyenladau.common.enums.ContentStatus.valueOf(request.getStatus()))
                .code(request.getCode())
                .title(request.getTitle())
                .difficulty(difficultyEnum)
                .category(request.getCategory())
                .description(request.getDescription())
                .examples(serializeJson(request.getExamples()))
                .constraints(serializeJson(request.getConstraints()))
                .timeLimitSeconds(request.getTimeLimitSeconds() != null ? request.getTimeLimitSeconds()
                        : Math.min(10, executionLimits.getMaximumTimeLimitSeconds()))
                .boilerplateCode(serializeJson(request.getLanguages()))
                .acceptedRate(request.getAcceptedRate())
                .timeLimitDisplay(request.getTimeLimitDisplay())
                .build();

        // Add test cases
        if (request.getTestCases() != null) {
            for (CreateProblemRequest.TestCaseItem tcItem : request.getTestCases()) {
                TestCase tc = TestCase.builder()
                        .problem(problem)
                        .input(tcItem.getInput() != null ? tcItem.getInput() : "")
                        .expectedOutput(tcItem.getExpectedOutput())
                        .isHidden(Boolean.TRUE.equals(tcItem.getIsHidden()))
                        .orderIndex(problem.getTestCases().size() + 1)
                        .build();
                problem.getTestCases().add(tc);
            }
        }

        problem = problemRepository.save(problem);
        problemRepository.flush();
        audit.record("PROBLEM_CREATED", "PROBLEM", problem.getId(), Map.of(), snapshot(problem));
        log.info("Admin created problem: {} — {}", problem.getCode(), problem.getTitle());

        return toAdminDetailResponse(problem);
    }

    /**
     * Update an existing problem. Only provided (non-null) fields are updated.
     */
    @Transactional
    public AdminProblemResponse updateProblem(Long id, UpdateProblemRequest request) {
        validateTimeLimit(request.getTimeLimitSeconds());
        Problem problem = problemRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PROBLEM_NOT_FOUND));

        if (request.getVersion() != null && !Objects.equals(request.getVersion(), problem.getVersion())) throw new AppException(ErrorCode.STALE_CONTENT);
        var before = snapshot(problem);

        // Update code (check uniqueness if changed)
        if (request.getCode() != null && !request.getCode().equals(problem.getCode())) {
            if (problemRepository.findByCode(request.getCode()).isPresent()) {
                throw new AppException(ErrorCode.PROBLEM_CODE_ALREADY_EXISTS);
            }
            problem.setCode(request.getCode());
        }

        if (request.getTitle() != null) {
            problem.setTitle(request.getTitle());
        }

        if (request.getDifficulty() != null) {
            try {
                problem.setDifficulty(Difficulty.valueOf(request.getDifficulty().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new AppException(ErrorCode.INVALID_DIFFICULTY);
            }
        }

        if (request.getCategory() != null) {
            problem.setCategory(request.getCategory());
        }

        if (request.getDescription() != null) {
            problem.setDescription(request.getDescription());
        }

        if (request.getExamples() != null) {
            problem.setExamples(serializeJson(request.getExamples()));
        }

        if (request.getConstraints() != null) {
            problem.setConstraints(serializeJson(request.getConstraints()));
        }

        if (request.getTimeLimitSeconds() != null) {
            problem.setTimeLimitSeconds(request.getTimeLimitSeconds());
        }

        if (request.getLanguages() != null) {
            problem.setBoilerplateCode(serializeJson(request.getLanguages()));
        }

        if (request.getAcceptedRate() != null) {
            problem.setAcceptedRate(request.getAcceptedRate());
        }

        if (request.getTimeLimitDisplay() != null) {
            problem.setTimeLimitDisplay(request.getTimeLimitDisplay());
        }

        // Replace test cases if provided
        if (request.getTestCases() != null) {
            problem.getTestCases().clear();
            for (CreateProblemRequest.TestCaseItem tcItem : request.getTestCases()) {
                TestCase tc = TestCase.builder()
                        .problem(problem)
                        .input(tcItem.getInput() != null ? tcItem.getInput() : "")
                        .expectedOutput(tcItem.getExpectedOutput())
                        .isHidden(Boolean.TRUE.equals(tcItem.getIsHidden()))
                        .orderIndex(problem.getTestCases().size() + 1)
                        .build();
                problem.getTestCases().add(tc);
            }
        }

        problem = problemRepository.save(problem);
        problemRepository.flush();
        audit.record("PROBLEM_UPDATED", "PROBLEM", id, before, snapshot(problem));
        log.info("Admin updated problem id={}: {} — {}", id, problem.getCode(), problem.getTitle());

        return toAdminDetailResponse(problem);
    }

    /**
     * Delete a problem and its related submissions.
     */
    @Transactional
    public void deleteProblem(Long id) {
        Problem problem = problemRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PROBLEM_NOT_FOUND));

        var before = snapshot(problem);
        problem.setStatus(com.luyenladau.common.enums.ContentStatus.ARCHIVED);
        problemRepository.save(problem);
        audit.record("PROBLEM_ARCHIVED", "PROBLEM", id, before, snapshot(problem));
    }

    @Transactional
    public AdminProblemResponse setStatus(Long id, com.luyenladau.common.enums.ContentStatus status, Long version) {
        var problem = problemRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.PROBLEM_NOT_FOUND));
        if (!Objects.equals(version, problem.getVersion())) throw new AppException(ErrorCode.STALE_CONTENT);
        if (status == com.luyenladau.common.enums.ContentStatus.PUBLISHED && (problem.getTestCases().isEmpty()
                || parseLanguages(problem.getBoilerplateCode()).isEmpty() || problem.getDescription() == null || problem.getDescription().isBlank()))
            throw new AppException(ErrorCode.INVALID_REQUEST);
        var before = snapshot(problem); problem.setStatus(status); problemRepository.save(problem); problemRepository.flush();
        audit.record("PROBLEM_STATUS_CHANGED", "PROBLEM", id, before, snapshot(problem));
        return toAdminDetailResponse(problem);
    }

    private Map<String, Object> snapshot(Problem problem) {
        var result = new LinkedHashMap<String, Object>();
        result.put("code", problem.getCode()); result.put("title", problem.getTitle()); result.put("status", problem.getStatus());
        result.put("version", problem.getVersion()); result.put("difficulty", problem.getDifficulty()); result.put("category", problem.getCategory());
        result.put("description", problem.getDescription()); result.put("tests", problem.getTestCases().size());
        return result;
    }

    // ── Mapping helpers ──────────────────────────────────────

    private void validateTimeLimit(Integer seconds) {
        if (seconds != null && (seconds < 1 || seconds > executionLimits.getMaximumTimeLimitSeconds())) {
            throw new AppException(ErrorCode.INVALID_TIME_LIMIT);
        }
    }

    private AdminProblemResponse toAdminListResponse(Problem p) {
        return AdminProblemResponse.builder()
                .id(p.getId())
                .status(p.getStatus().name()).version(p.getVersion())
                .code(p.getCode())
                .title(p.getTitle())
                .difficulty(p.getDifficulty().name())
                .category(p.getCategory())
                .acceptedRate(p.getAcceptedRate())
                .timeLimitDisplay(p.getTimeLimitDisplay())
                .timeLimitSeconds(p.getTimeLimitSeconds())
                .testCaseCount(p.getTestCases() != null ? p.getTestCases().size() : 0)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private AdminProblemResponse toAdminDetailResponse(Problem p) {
        return AdminProblemResponse.builder()
                .id(p.getId())
                .status(p.getStatus().name()).version(p.getVersion())
                .code(p.getCode())
                .title(p.getTitle())
                .difficulty(p.getDifficulty().name())
                .category(p.getCategory())
                .description(p.getDescription())
                .acceptedRate(p.getAcceptedRate())
                .timeLimitDisplay(p.getTimeLimitDisplay())
                .timeLimitSeconds(p.getTimeLimitSeconds())
                .examples(parseExamples(p.getExamples()))
                .constraints(parseConstraints(p.getConstraints()))
                .languages(parseLanguages(p.getBoilerplateCode()))
                .testCases(p.getTestCases() != null
                        ? p.getTestCases().stream()
                            .map(tc -> AdminProblemResponse.TestCaseItem.builder()
                                    .id(tc.getId())
                                    .input(tc.getInput())
                                    .expectedOutput(tc.getExpectedOutput())
                                    .isHidden(tc.getIsHidden())
                                    .orderIndex(tc.getOrderIndex())
                                    .build())
                            .collect(Collectors.toList())
                        : Collections.emptyList())
                .testCaseCount(p.getTestCases() != null ? p.getTestCases().size() : 0)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    // ── JSON helpers ─────────────────────────────────────────

    private String serializeJson(Object obj) {
        if (obj == null) return null;
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.warn("Failed to serialize JSON: {}", e.getMessage());
            return null;
        }
    }

    private List<AdminProblemResponse.ExampleItem> parseExamples(String json) {
        if (json == null) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("Failed to parse examples JSON: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private List<String> parseConstraints(String json) {
        if (json == null) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("Failed to parse constraints JSON: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private Map<String, AdminProblemResponse.LanguageBoilerplate> parseLanguages(String json) {
        if (json == null) return Collections.emptyMap();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("Failed to parse boilerplate JSON: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }
}
