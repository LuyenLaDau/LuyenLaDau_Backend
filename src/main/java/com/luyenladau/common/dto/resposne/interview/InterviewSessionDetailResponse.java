package com.luyenladau.common.dto.resposne.interview;

import com.luyenladau.domain.interview.enums.SeniorityLevel;
import com.luyenladau.domain.interview.enums.SessionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewSessionDetailResponse {
    private UUID sessionId;
    private UUID retryOfSessionId;
    private String interviewMode;
    private Long userId;
    private Integer durationMinutes;
    private Instant deadline;
    private String language;
    private Boolean strictMode;
    private Boolean lastQuestionAsked;
    private String jobDescription;
    private UUID pendingTurnId;
    private String personaCode;
    private String personaName;
    private String targetRole;
    private SeniorityLevel seniorityLevel;
    private SessionStatus status;
    private Instant startedAt;
    private Instant endedAt;
    private List<SessionMessageResponse> messages;
}
