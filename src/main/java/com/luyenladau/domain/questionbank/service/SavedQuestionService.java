package com.luyenladau.domain.questionbank.service;

import com.luyenladau.common.dto.resposne.questionbank.QuestionBankResponse;
import com.luyenladau.common.enums.ContentStatus;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.questionbank.entity.SavedQuestion;
import com.luyenladau.domain.questionbank.entity.SavedQuestion.StudyStatus;
import com.luyenladau.domain.questionbank.repository.*;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class SavedQuestionService {
    public record SaveRequest(@Size(max = 4000) String notes, StudyStatus studyStatus, @PositiveOrZero Long version) {}
    public record SavedResponse(UUID id, QuestionBankResponse question, String notes, StudyStatus studyStatus,
            Long version, LocalDateTime savedAt, LocalDateTime updatedAt) {}
    public record Summary(long total, long toReview, long reviewing, long mastered) {}
    private final SavedQuestionRepository saved;
    private final QuestionBankRepository questions;
    private final UserRepository users;
    private final QuestionBankService questionService;

    public SavedResponse save(Long userId, UUID questionId, SaveRequest request) {
        // Serialise saves by owner so retries and simultaneous tabs cannot create duplicates.
        var user = users.findLockedById(userId).orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        if (!user.isEnabled()) throw new AppException(ErrorCode.UNAUTHORIZED);
        var existing = saved.findByUserIdAndQuestionId(userId, questionId);
        var item = existing.orElseGet(SavedQuestion::new);
        if (existing.isEmpty()) {
            var question = questions.findById(questionId).filter(q -> q.getStatus() == ContentStatus.PUBLISHED)
                    .orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
            item.setUser(user); item.setQuestion(question);
        } else if (item.getQuestion().getStatus() == ContentStatus.DRAFT) {
            throw new AppException(ErrorCode.QUESTION_NOT_FOUND);
        }
        if (request.version() != null && !Objects.equals(request.version(), item.getVersion())) throw new AppException(ErrorCode.STALE_CONTENT);
        if (request.notes() != null) item.setNotes(request.notes());
        if (request.studyStatus() != null) item.setStudyStatus(request.studyStatus());
        return response(saved.saveAndFlush(item));
    }

    @Transactional(readOnly = true)
    public Page<SavedResponse> list(Long userId, String category, String level, String keyword, StudyStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new AppException(ErrorCode.INVALID_REQUEST);
        return saved.search(userId, clean(category), clean(level), clean(keyword), status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt", "id"))).map(this::response);
    }

    @Transactional(readOnly = true)
    public SavedResponse get(Long userId, UUID questionId) {
        return saved.findByUserIdAndQuestionId(userId, questionId).filter(s -> s.getQuestion().getStatus() != ContentStatus.DRAFT)
                .map(this::response).orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
    }

    public void delete(Long userId, UUID questionId) {
        users.findLockedById(userId).orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        saved.findByUserIdAndQuestionId(userId, questionId).ifPresent(saved::delete);
    }

    @Transactional(readOnly = true)
    public Summary summary(Long userId) {
        var counts = new EnumMap<StudyStatus, Long>(StudyStatus.class);
        saved.counts(userId).forEach(row -> counts.put((StudyStatus) row[0], ((Number) row[1]).longValue()));
        return new Summary(counts.values().stream().mapToLong(Long::longValue).sum(), counts.getOrDefault(StudyStatus.TO_REVIEW, 0L),
                counts.getOrDefault(StudyStatus.REVIEWING, 0L), counts.getOrDefault(StudyStatus.MASTERED, 0L));
    }

    @Transactional(readOnly = true)
    public List<UUID> savedIds(Long userId, List<UUID> ids) {
        if (ids.size() > 100) throw new AppException(ErrorCode.INVALID_REQUEST);
        return ids.isEmpty() ? List.of() : saved.savedIds(userId, ids);
    }

    private String clean(String value) { return value == null ? "" : value.trim(); }
    private SavedResponse response(SavedQuestion item) {
        return new SavedResponse(item.getId(), questionService.toResponse(item.getQuestion()), item.getNotes(), item.getStudyStatus(),
                item.getVersion(), item.getSavedAt(), item.getUpdatedAt());
    }
}
