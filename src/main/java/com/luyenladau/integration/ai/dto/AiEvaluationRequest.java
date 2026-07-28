package com.luyenladau.integration.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiEvaluationRequest {
    private String questionId;
    private String questionText;
    private String candidateAnswer;
    private String referenceAnswer;
}
