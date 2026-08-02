package com.luyenladau.common.dto.resposne.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewTurnAiResponse {
    private String status;

    @JsonProperty("persona_used")
    private String personaUsed;

    @JsonProperty("interviewer_reply")
    private String interviewerReply;

    @JsonProperty("is_followup")
    private Boolean isFollowup;
}
