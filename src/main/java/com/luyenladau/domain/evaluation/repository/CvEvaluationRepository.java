package com.luyenladau.domain.evaluation.repository;

import com.luyenladau.domain.evaluation.entity.CvEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CvEvaluationRepository extends JpaRepository<CvEvaluation, UUID> {
    void deleteByUserId(Long userId);
    List<CvEvaluation> findByUserIdOrderByCreatedAtDesc(Long userId);
    @org.springframework.data.jpa.repository.Query("select e.id as id, e.candidateName as candidateName, e.fileName as fileName, e.fileSize as fileSize, " +
            "e.createdAt as createdAt, e.totalScore as totalScore, e.atsScore as atsScore, e.verdict as verdict, " +
            "e.targetRole as targetRole, e.rubricsJson as rubricsJson from CvEvaluation e where e.userId = :userId order by e.createdAt desc")
    List<CvEvaluationHistoryView> findHistory(@org.springframework.data.repository.query.Param("userId") Long userId);
    java.util.Optional<CvEvaluation> findByIdAndUserId(UUID id, Long userId);
    java.util.Optional<CvEvaluation> findByRequestIdAndUserId(UUID requestId, Long userId);
    java.util.Optional<CvEvaluation> findByGuestId(UUID guestId);
    java.util.Optional<CvEvaluation> findByIdAndGuestId(UUID id, UUID guestId);
}
