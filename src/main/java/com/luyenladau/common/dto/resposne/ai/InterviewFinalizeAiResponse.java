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

        private List<String> strengths;
        private List<String> weaknesses;
        private List<String> recommendations;

        @JsonProperty("summary_comment")
        private String summaryComment;
    }
}
