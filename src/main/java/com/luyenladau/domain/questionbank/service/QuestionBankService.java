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
    private final com.luyenladau.domain.admin.service.AdminAuditService audit;

    /**
     * Get paginated list of questions with optional filters.
     */
    public Page<QuestionBankResponse> getQuestions(String category, String level, String domain,
                                                    String keyword, int page, int size) {
        return list(category, level, domain, keyword, page, size, false);
    }

    public Page<QuestionBankResponse> getAdminQuestions(String category, String level, String domain, String keyword, int page, int size) {
        return list(category, level, domain, keyword, page, size, true);
    }

    private Page<QuestionBankResponse> list(String category, String level, String domain, String keyword, int page, int size, boolean admin) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        String categoryParam = (category != null && !category.isBlank()) ? category.trim() : null;
        String levelParam = (level != null && !level.isBlank()) ? level.trim() : null;
        String domainParam = (domain != null && !domain.isBlank()) ? domain.trim() : null;
        String keywordParam = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "created_at", "id"));
        Page<QuestionBank> entities = admin ? questionBankRepository.findWithFilters(categoryParam, levelParam, domainParam, keywordParam, pageable)
                : questionBankRepository.findPublishedWithFilters(categoryParam, levelParam, domainParam, keywordParam, pageable);
        return entities.map(this::toResponse);
    }

    /**
     * Get a single question by ID.
     */
    public QuestionBankResponse getQuestionById(UUID id) {
        QuestionBank entity = questionBankRepository.findById(id)
                .filter(question -> question.getStatus() == com.luyenladau.common.enums.ContentStatus.PUBLISHED)
                .orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
        return toResponse(entity);
    }

    public QuestionBankResponse getAdminQuestionById(UUID id) {
        return toResponse(questionBankRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND)));
    }

    /**
     * Create a new question.
     */
    @Transactional
    public QuestionBankResponse createQuestion(CreateQuestionBankRequest request) {
        checkDuplicate(request.getQuestion(), null);
        QuestionBank entity = QuestionBank.builder()
                .fingerprint(fingerprint(request.getQuestion()))
                .status(request.getStatus() == null ? com.luyenladau.common.enums.ContentStatus.DRAFT : com.luyenladau.common.enums.ContentStatus.valueOf(request.getStatus()))
                .category(request.getCategory())
                .domain(request.getDomain())
                .level(request.getLevel())
                .question(request.getQuestion())
                .answer(request.getAnswer())
                .targetRoles(request.getTargetRoles())
                .skills(request.getSkills())
                .build();

        QuestionBank saved = questionBankRepository.save(entity);
        questionBankRepository.flush();
        audit.record("QUESTION_CREATED", "QUESTION", saved.getId(), java.util.Map.of(), snapshot(saved));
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
        var seen = new java.util.HashSet<String>();
        for (var request : requests) {
            checkDuplicate(request.getQuestion(), null);
            if (!seen.add(fingerprint(request.getQuestion()))) throw new AppException(ErrorCode.CONTENT_DUPLICATE);
        }
        java.util.List<QuestionBank> entities = requests.stream()
                .map(req -> QuestionBank.builder()
                        .fingerprint(fingerprint(req.getQuestion()))
                        .status(req.getStatus() == null ? com.luyenladau.common.enums.ContentStatus.DRAFT : com.luyenladau.common.enums.ContentStatus.valueOf(req.getStatus()))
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
        questionBankRepository.flush();
        saved.forEach(question -> audit.record("QUESTION_IMPORTED", "QUESTION", question.getId(), java.util.Map.of(), snapshot(question)));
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

        if (request.getVersion() != null && !java.util.Objects.equals(entity.getVersion(), request.getVersion())) throw new AppException(ErrorCode.STALE_CONTENT);
        var before = snapshot(entity);
        if (request.getQuestion() != null) { checkDuplicate(request.getQuestion(), id); entity.setFingerprint(fingerprint(request.getQuestion())); }

        if (request.getCategory() != null) entity.setCategory(request.getCategory());
        if (request.getDomain() != null) entity.setDomain(request.getDomain());
        if (request.getLevel() != null) entity.setLevel(request.getLevel());
        if (request.getQuestion() != null) entity.setQuestion(request.getQuestion());
        if (request.getAnswer() != null) entity.setAnswer(request.getAnswer());
        if (request.getTargetRoles() != null) entity.setTargetRoles(request.getTargetRoles());
        if (request.getSkills() != null) entity.setSkills(request.getSkills());

        QuestionBank saved = questionBankRepository.save(entity);
        questionBankRepository.flush();
        audit.record("QUESTION_UPDATED", "QUESTION", id, before, snapshot(saved));
        log.info("Updated question bank entry: {}", saved.getId());
        return toResponse(saved);
    }

    /**
     * Delete a question by ID.
     */
    @Transactional
    public void deleteQuestion(UUID id) {
        var question = questionBankRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
        var before = snapshot(question); question.setStatus(com.luyenladau.common.enums.ContentStatus.ARCHIVED);
        questionBankRepository.save(question);
        audit.record("QUESTION_ARCHIVED", "QUESTION", id, before, snapshot(question));
    }

    @Transactional
    public QuestionBankResponse setStatus(UUID id, com.luyenladau.common.enums.ContentStatus status, Long version) {
        var question = questionBankRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
        if (!java.util.Objects.equals(question.getVersion(), version)) throw new AppException(ErrorCode.STALE_CONTENT);
        var before = snapshot(question); question.setStatus(status); questionBankRepository.save(question); questionBankRepository.flush();
        audit.record("QUESTION_STATUS_CHANGED", "QUESTION", id, before, snapshot(question));
        return toResponse(question);
    }

    private String fingerprint(String text) {
        if (text == null || text.isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST);
        try {
            byte[] normalized = text.strip().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(normalized));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private void checkDuplicate(String text, UUID except) {
        String hash = fingerprint(text);
        boolean exists = except == null ? questionBankRepository.existsByFingerprint(hash) || questionBankRepository.existsByQuestionIgnoreCase(text.trim())
                : questionBankRepository.existsByFingerprintAndIdNot(hash, except) || questionBankRepository.existsByQuestionIgnoreCaseAndIdNot(text.trim(), except);
        if (exists) throw new AppException(ErrorCode.CONTENT_DUPLICATE);
    }
    private java.util.Map<String, Object> snapshot(QuestionBank question) {
        var result = new java.util.LinkedHashMap<String, Object>();
        result.put("question", question.getQuestion()); result.put("answer", question.getAnswer()); result.put("category", question.getCategory());
        result.put("level", question.getLevel()); result.put("domain", question.getDomain()); result.put("skills", question.getSkills());
        result.put("targetRoles", question.getTargetRoles()); result.put("status", question.getStatus()); result.put("version", question.getVersion());
        return result;
    }

    /**
     * Get distinct filter options for the frontend dropdowns.
     */
    public QuestionBankFiltersResponse getFilters() {
        return QuestionBankFiltersResponse.builder().categories(questionBankRepository.findPublishedDistinctCategories())
                .levels(questionBankRepository.findPublishedDistinctLevels()).domains(questionBankRepository.findPublishedDistinctDomains()).build();
    }
    public QuestionBankFiltersResponse getAdminFilters() {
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
                .status(entity.getStatus().name()).version(entity.getVersion())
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
