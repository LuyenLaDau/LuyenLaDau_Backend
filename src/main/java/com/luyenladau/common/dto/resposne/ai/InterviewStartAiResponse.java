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

    private String greeting;

    @JsonProperty("first_question")
    private String firstQuestion;
}
