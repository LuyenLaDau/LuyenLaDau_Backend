package com.luyenladau.domain.questionbank.service;

import com.luyenladau.common.dto.request.questionbank.CreateQuestionBankRequest;
import com.luyenladau.common.dto.request.questionbank.UpdateQuestionBankRequest;
import com.luyenladau.common.dto.resposne.questionbank.QuestionBankFiltersResponse;
import com.luyenladau.common.dto.resposne.questionbank.QuestionBankResponse;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionBankService {

    public static final int MAX_PAGE_SIZE = 100;

    private final QuestionBankRepository questionBankRepository;

    /**
     * Get paginated list of questions with optional filters.
     */
    public Page<QuestionBankResponse> getQuestions(String category, String level, String domain,
                                                    String keyword, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        String categoryParam = (category != null && !category.isBlank()) ? category.trim() : null;
        String levelParam = (level != null && !level.isBlank()) ? level.trim() : null;
        String domainParam = (domain != null && !domain.isBlank()) ? domain.trim() : null;
        String keywordParam = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "created_at", "id"));
        Page<QuestionBank> entities = questionBankRepository.findWithFilters(
                categoryParam, levelParam, domainParam, keywordParam, pageable
        );
        return entities.map(this::toResponse);
    }

    /**
     * Get a single question by ID.
     */
    public QuestionBankResponse getQuestionById(UUID id) {
        QuestionBank entity = questionBankRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
        return toResponse(entity);
    }

    /**
     * Create a new question.
     */
    @Transactional
    public QuestionBankResponse createQuestion(CreateQuestionBankRequest request) {
        QuestionBank entity = QuestionBank.builder()
                .category(request.getCategory())
                .domain(request.getDomain())
                .level(request.getLevel())
                .question(request.getQuestion())
                .answer(request.getAnswer())
                .targetRoles(request.getTargetRoles())
                .skills(request.getSkills())
                .build();

        QuestionBank saved = questionBankRepository.save(entity);
        log.info("Created question bank entry: {}", saved.getId());
        return toResponse(saved);
    }

    /**
     * Batch create questions from a list (e.g. JSON import).
     */
    @Transactional
    public java.util.List<QuestionBankResponse> batchCreateQuestions(java.util.List<CreateQuestionBankRequest> requests) {
        if (requests == null || requests.isEmpty() || requests.size() > 100 || requests.stream().anyMatch(java.util.Objects::isNull)) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        java.util.List<QuestionBank> entities = requests.stream()
                .map(req -> QuestionBank.builder()
                        .category(req.getCategory())
                        .domain(req.getDomain())
                        .level(req.getLevel())
                        .question(req.getQuestion())
                        .answer(req.getAnswer())
                        .targetRoles(req.getTargetRoles() != null ? req.getTargetRoles() : new java.util.ArrayList<>())
                        .skills(req.getSkills() != null ? req.getSkills() : new java.util.ArrayList<>())
                        .build())
                .collect(java.util.stream.Collectors.toList());

        java.util.List<QuestionBank> saved = questionBankRepository.saveAll(entities);
        log.info("Batch created {} question bank entries", saved.size());
        return saved.stream().map(this::toResponse).collect(java.util.stream.Collectors.toList());
    }

    /**
     * Update an existing question (partial update).
     */
    @Transactional
    public QuestionBankResponse updateQuestion(UUID id, UpdateQuestionBankRequest request) {
        QuestionBank entity = questionBankRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));

        if (request.getCategory() != null) entity.setCategory(request.getCategory());
        if (request.getDomain() != null) entity.setDomain(request.getDomain());
        if (request.getLevel() != null) entity.setLevel(request.getLevel());
        if (request.getQuestion() != null) entity.setQuestion(request.getQuestion());
        if (request.getAnswer() != null) entity.setAnswer(request.getAnswer());
        if (request.getTargetRoles() != null) entity.setTargetRoles(request.getTargetRoles());
        if (request.getSkills() != null) entity.setSkills(request.getSkills());

        QuestionBank saved = questionBankRepository.save(entity);
        log.info("Updated question bank entry: {}", saved.getId());
        return toResponse(saved);
    }

    /**
     * Delete a question by ID.
     */
    @Transactional
    public void deleteQuestion(UUID id) {
        if (!questionBankRepository.existsById(id)) {
            throw new AppException(ErrorCode.QUESTION_NOT_FOUND);
        }
        questionBankRepository.deleteById(id);
        log.info("Deleted question bank entry: {}", id);
    }

    /**
     * Get distinct filter options for the frontend dropdowns.
     */
    public QuestionBankFiltersResponse getFilters() {
        return QuestionBankFiltersResponse.builder()
                .categories(questionBankRepository.findDistinctCategories())
                .levels(questionBankRepository.findDistinctLevels())
                .domains(questionBankRepository.findDistinctDomains())
                .build();
    }

    // ── Mapper ──────────────────────────────────────────────────

    private QuestionBankResponse toResponse(QuestionBank entity) {
        return QuestionBankResponse.builder()
                .id(entity.getId())
                .category(entity.getCategory())
                .domain(entity.getDomain())
                .targetRoles(entity.getTargetRoles())
                .level(entity.getLevel())
                .skills(entity.getSkills())
                .question(entity.getQuestion())
                .answer(entity.getAnswer())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
