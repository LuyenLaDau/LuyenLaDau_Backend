package com.luyenladau.domain.evaluation.repository;

import com.luyenladau.domain.evaluation.entity.CvEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CvEvaluationRepository extends JpaRepository<CvEvaluation, UUID> {
    List<CvEvaluation> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<CvEvaluation> findTop30ByOrderByCreatedAtDesc();
}
