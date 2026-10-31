package com.luyenladau.common.dto.resposne.interview;

import com.luyenladau.domain.interview.enums.SeniorityLevel;
import com.luyenladau.domain.interview.enums.SessionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record InterviewAttemptResponse(UUID sessionId, UUID retryOfSessionId, String targetRole,
        SeniorityLevel seniorityLevel, String personaName, Integer durationMinutes, String language,
        Boolean strictMode, SessionStatus status, Instant startedAt, Instant endedAt, BigDecimal overallScore) {}
