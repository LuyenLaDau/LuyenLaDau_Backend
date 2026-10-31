package com.luyenladau.domain.interview.repository;

import com.luyenladau.domain.interview.entity.SessionFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SessionFeedbackRepository extends JpaRepository<SessionFeedback, UUID> {
    java.util.List<SessionFeedback> findBySessionUserIdOrderByCreatedAtDesc(Long userId);
    void deleteBySessionUserId(Long userId);
    Optional<SessionFeedback> findBySessionId(UUID sessionId);
}
