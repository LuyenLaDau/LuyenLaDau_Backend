package com.luyenladau.common.dto.request.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewTurnAiRequest {
    @JsonProperty("session_id")
    private String sessionId;
    private String language;
    private String phase;
    @JsonProperty("remaining_seconds")
    private Integer remainingSeconds;
    private String persona;

    @JsonProperty("target_role")
    private String targetRole;

    @JsonProperty("seniority_level")
    private String seniorityLevel;

    private List<TurnMessageDto> history;

    @JsonProperty("candidate_answer")
    private String candidateAnswer;

    @JsonProperty("job_description")
    private String jobDescription;

    @JsonProperty("context_documents")
    private List<String> contextDocuments;
}
