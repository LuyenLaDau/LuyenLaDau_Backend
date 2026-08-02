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
    List<InterviewSession> findByUserIdOrderByStartedAtDesc(UUID userId);
    Optional<InterviewSession> findByIdAndUserId(UUID id, UUID userId);
    List<InterviewSession> findByUserIdAndStatus(UUID userId, SessionStatus status);
}
