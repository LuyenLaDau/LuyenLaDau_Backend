package com.luyenladau.common.dto.resposne.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewFinalizeAiResponse {
    private String status;
    private FinalizeData data;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FinalizeData {
        @JsonProperty("overall_score")
        private BigDecimal overallScore;

        @JsonProperty("overall_rating")
        private String overallRating;

        @JsonProperty("technical_score")
        private BigDecimal technicalScore;

        @JsonProperty("communication_score")
        private BigDecimal communicationScore;

        @JsonProperty("problem_solving_score")
        private BigDecimal problemSolvingScore;

        @JsonProperty("system_design_score")
        private BigDecimal systemDesignScore;

        @JsonProperty("confidence_score")
        private BigDecimal confidenceScore;

        @JsonProperty("culture_fit_score")
        private BigDecimal cultureFitScore;

        private List<RubricItemAi> rubrics;

        private List<String> strengths;
        private List<String> weaknesses;
        private List<String> recommendations;

        @JsonProperty("summary_comment")
        private String summaryComment;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RubricItemAi {
        private String name;
        private BigDecimal score;

        @JsonProperty("max_score")
        private BigDecimal maxScore;

        private String status;
        private String feedback;
    }
}
