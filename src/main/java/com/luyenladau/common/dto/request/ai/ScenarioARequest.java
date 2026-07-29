package com.luyenladau.common.dto.request.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScenarioARequest {
    @JsonProperty("candidate_answer")
    private String candidateAnswer;

    @JsonProperty("reference_answer")
    private String referenceAnswer;
}
