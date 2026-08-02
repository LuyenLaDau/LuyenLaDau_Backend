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
public class InterviewStartAiResponse {
    private String status;

    @JsonProperty("persona_used")
    private String personaUsed;

    @JsonProperty("target_role")
    private String targetRole;

    @JsonProperty("seniority_level")
    private String seniorityLevel;

    private String greeting;

    @JsonProperty("first_question")
    private String firstQuestion;
}
