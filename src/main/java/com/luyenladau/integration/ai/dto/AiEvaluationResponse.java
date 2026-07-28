package com.luyenladau.integration.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiEvaluationResponse {
    private Double bertScore;
    private Double relevanceScore;
    private Boolean isHallucinated;
    private String feedback;
}
