package com.luyenladau.common.dto.resposne.ai;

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
public class ScenarioBResponse {

    @JsonProperty("answer_relevance_score")
    private Double answerRelevanceScore;

    @JsonProperty("generated_questions")
    private List<String> generatedQuestions;

    @JsonProperty("similarities")
    private List<Double> similarities;

    @JsonProperty("rating")
    private String rating;
}
