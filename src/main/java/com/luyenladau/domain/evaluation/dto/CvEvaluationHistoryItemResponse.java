package com.luyenladau.domain.evaluation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvEvaluationHistoryItemResponse {
    private String id;
    private String candidateName;
    private String fileName;
    private String fileSize;
    private String date;
    private Double totalScore;
    private Double maxScore;
    private Double atsScore;
    private String verdict;
    private String verdictType; // "success" | "warning" | "error" | "info"
    private String targetRole;
    private Object categories;
}
