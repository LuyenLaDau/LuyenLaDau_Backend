package com.luyenladau.integration.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiEvaluationRequest {
    @JsonProperty("question_text")
    private String questionText;

    @JsonProperty("candidate_answer")
    private String candidateAnswer;

    @JsonProperty("reference_answer")
    private String referenceAnswer;
}
