package com.luyenladau.common.dto.resposne.interview;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewFeedbackResponse {
    private String integrityReportJson;
    private UUID feedbackId;
    private UUID sessionId;
    private BigDecimal overallScore;
    private String overallRating;
    private BigDecimal technicalScore;
    private BigDecimal communicationScore;
    private BigDecimal problemSolvingScore;
    private BigDecimal systemDesignScore;
    private BigDecimal confidenceScore;
    private BigDecimal cultureFitScore;
    private String rubricsJson;
    private String strengths;
    private String weaknesses;
    private String recommendations;
    private String summaryComment;
    private Instant createdAt;
}
