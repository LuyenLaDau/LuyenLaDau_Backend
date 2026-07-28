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
public class AiEvaluationResponse {
    @JsonProperty("bert_score")
    private Double bertScore;
    @JsonProperty("relevance_score")
    private Double relevanceScore;
    @JsonProperty("is_hallucinated")
    private Boolean isHallucinated;

    private String feedback;
}
