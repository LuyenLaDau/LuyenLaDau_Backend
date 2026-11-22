package com.luyenladau.domain.codeexecution.repository;

import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.domain.codeexecution.entity.Submission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface SubmissionRepository extends JpaRepository<Submission, String> {
    interface AcceptanceCount {
        Long getProblemId();
        long getTotal();
        long getAccepted();
    }

    // Sandbox runs have no verdict. Infrastructure failures must not penalize users.
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT problem_id AS "problemId", count(*) AS total,
                   count(*) FILTER (WHERE verdict = 'ACCEPTED') AS accepted
            FROM submissions WHERE problem_id IN (:ids)
              AND verdict IN ('ACCEPTED','WRONG_ANSWER','TIME_LIMIT_EXCEEDED','RUNTIME_ERROR','COMPILE_ERROR')
              AND status IN ('SUCCESS','ERROR','TIMEOUT','COMPILE_ERROR')
            GROUP BY problem_id
            """, nativeQuery = true)
    List<AcceptanceCount> acceptanceCounts(@org.springframework.data.repository.query.Param("ids") List<Long> ids);

    boolean existsByProblemIdAndUserIdAndVerdictIsNotNull(Long problemId, Long userId);

    long countByUserIdAndVerdictIsNotNull(Long userId);
    long countByUserIdAndVerdict(Long userId, com.luyenladau.common.enums.Verdict verdict);

    java.util.Optional<Submission> findByIdAndUserId(String id, Long userId);

    List<Submission> findByProblemIdAndUserIdAndVerdictIsNotNullOrderByCreatedAtDesc(Long problemId, Long userId);

    /**
     * Find all submissions by user, ordered by creation time descending.
     */
    Page<Submission> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    /**
     * Find submissions by status (useful for monitoring/admin).
     */
    List<Submission> findByStatus(SubmissionStatus status);

    /**
     * Count submissions by user within a time window (for rate limiting checks).
     */
    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime after);

    /**
     * Count submissions by client IP within a time window (for rate limiting checks).
     */
    long countByClientIpAndCreatedAtAfter(String clientIp, LocalDateTime after);

    /**
     * Find all submissions for a specific problem by a user (submission history).
     */
    List<Submission> findByProblemIdAndUserIdOrderByCreatedAtDesc(Long problemId, Long userId);

    /**
     * Find the latest submission for a problem by a user.
     */
    java.util.Optional<Submission> findFirstByProblemIdAndUserIdOrderByCreatedAtDesc(Long problemId, Long userId);

    /**
     * Delete all submissions for a given problem (cascade delete when problem is removed).
     */
    void deleteByProblemId(Long problemId);

    /**
     * Delete all submissions by a given user (cascade delete when user is removed).
     */
    void deleteByUserId(Long userId);
}
