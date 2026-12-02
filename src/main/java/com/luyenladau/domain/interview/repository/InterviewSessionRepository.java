package com.luyenladau.domain.interview.repository;

import com.luyenladau.domain.interview.entity.InterviewSession;
import com.luyenladau.domain.interview.enums.SessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface InterviewSessionRepository extends JpaRepository<InterviewSession, UUID> {
    @org.springframework.data.jpa.repository.Query(value = """
        select new com.luyenladau.common.dto.resposne.interview.InterviewAttemptResponse(
            s.id, s.retryOfSessionId, s.targetRole, s.seniorityLevel, p.name, s.durationMinutes,
            s.language, s.strictMode, s.status, s.startedAt, s.endedAt, f.overallScore)
        from InterviewSession s join s.persona p left join SessionFeedback f on f.session.id = s.id
        where s.userId = :userId order by s.startedAt desc, s.id desc
        """, countQuery = "select count(s) from InterviewSession s where s.userId = :userId")
    org.springframework.data.domain.Page<com.luyenladau.common.dto.resposne.interview.InterviewAttemptResponse> findAttempts(
            @org.springframework.data.repository.query.Param("userId") Long userId, org.springframework.data.domain.Pageable pageable);
    Optional<InterviewSession> findByStartRequestIdAndUserId(UUID startRequestId, Long userId);
    Optional<InterviewSession> findByGuestId(UUID guestId);
    Optional<InterviewSession> findByStartRequestIdAndGuestId(UUID startRequestId, UUID guestId);
    void deleteByUserId(Long userId);
    List<InterviewSession> findByUserIdOrderByStartedAtDesc(Long userId);
    Optional<InterviewSession> findByIdAndUserId(UUID id, Long userId);
    Optional<InterviewSession> findByIdAndGuestId(UUID id, UUID guestId);
    List<InterviewSession> findByUserIdAndStatus(Long userId, SessionStatus status);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from InterviewSession s where s.id = :id and s.userId = :userId")
    Optional<InterviewSession> findOwnedForUpdate(@org.springframework.data.repository.query.Param("id") UUID id,
                                               @org.springframework.data.repository.query.Param("userId") Long userId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from InterviewSession s where s.id = :id and s.guestId = :guestId")
    Optional<InterviewSession> findGuestOwnedForUpdate(@org.springframework.data.repository.query.Param("id") UUID id,
                                                       @org.springframework.data.repository.query.Param("guestId") UUID guestId);
}
