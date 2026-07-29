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
public class ScenarioAResponse {

    @JsonProperty("recall_coverage")
    private Double recallCoverage;

    @JsonProperty("precision_focus")
    private Double precisionFocus;

    @JsonProperty("f1_score")
    private Double f1Score;

    @JsonProperty("rating")
    private String rating;
}
