package com.luyenladau.domain.codeexecution.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.resposne.codeexecution.ProblemResponse;
import com.luyenladau.common.enums.Difficulty;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.codeexecution.entity.Problem;
import com.luyenladau.domain.codeexecution.entity.TestCase;
import com.luyenladau.domain.codeexecution.repository.ProblemRepository;
import com.luyenladau.domain.codeexecution.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProblemService {

    private final ProblemRepository problemRepository;
    private final TestCaseRepository testCaseRepository;
    private final ObjectMapper objectMapper;

    /**
     * List problems with optional filters.
     */
    @Transactional(readOnly = true)
    public Page<ProblemResponse> listProblems(String difficulty, String category, String search, Pageable pageable) {
        String difficultyParam = null;
        if (difficulty != null && !difficulty.isBlank()) {
            try {
                // Validate it's a real difficulty value, then pass as uppercase string
                difficultyParam = Difficulty.valueOf(difficulty.toUpperCase()).name();
            } catch (IllegalArgumentException ignored) {
                // Invalid difficulty filter — return all
            }
        }
        String categoryParam = (category != null && !category.isBlank()) ? category : null;
        String searchParam = (search != null && !search.isBlank()) ? search : null;

        return problemRepository.findPublishedWithFilters(difficultyParam, categoryParam, searchParam, pageable)
                .map(this::toListResponse);
    }

    /**
     * Get full problem detail with visible test cases.
     */
    @Transactional(readOnly = true)
    public ProblemResponse getProblemDetail(Long problemId) {
        Problem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new AppException(ErrorCode.PROBLEM_NOT_FOUND));
        if (problem.getStatus() == com.luyenladau.common.enums.ContentStatus.DRAFT) throw new AppException(ErrorCode.PROBLEM_NOT_FOUND);

        List<TestCase> visibleTestCases = testCaseRepository
                .findByProblemIdAndIsHiddenFalseOrderByOrderIndexAsc(problemId);

        return toDetailResponse(problem, visibleTestCases);
    }

    /**
     * Get problem entity by ID (internal use).
     */
    @Transactional(readOnly = true)
    public Problem getProblemEntity(Long problemId) {
        return problemRepository.findById(problemId)
                .filter(problem -> problem.getStatus() == com.luyenladau.common.enums.ContentStatus.PUBLISHED)
                .orElseThrow(() -> new AppException(ErrorCode.PROBLEM_NOT_FOUND));
    }

    // ── Mapping helpers ──────────────────────────────────────

    private ProblemResponse toListResponse(Problem p) {
        return ProblemResponse.builder()
                .id(p.getId())
                .status(p.getStatus().name())
                .code(p.getCode())
                .title(p.getTitle())
                .difficulty(p.getDifficulty().name())
                .category(p.getCategory())
                .acceptedRate(p.getAcceptedRate())
                .timeLimitDisplay(p.getTimeLimitDisplay())
                .timeLimitSeconds(p.getTimeLimitSeconds())
                .build();
    }

    private ProblemResponse toDetailResponse(Problem p, List<TestCase> visibleTestCases) {
        return ProblemResponse.builder()
                .id(p.getId())
                .status(p.getStatus().name())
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
                .testCases(visibleTestCases.stream()
                        .map(tc -> ProblemResponse.TestCaseItem.builder()
                                .id(tc.getId())
                                .input(tc.getInput())
                                .expectedOutput(tc.getExpectedOutput())
                                .orderIndex(tc.getOrderIndex())
                                .build())
                        .collect(Collectors.toList()))
                .build();
    }

    @SuppressWarnings("unchecked")
    private List<ProblemResponse.ExampleItem> parseExamples(String json) {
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

    private Map<String, ProblemResponse.LanguageBoilerplate> parseLanguages(String json) {
        if (json == null) return Collections.emptyMap();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("Failed to parse boilerplate JSON: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }
}
