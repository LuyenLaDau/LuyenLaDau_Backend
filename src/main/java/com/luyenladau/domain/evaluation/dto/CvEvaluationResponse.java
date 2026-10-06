package com.luyenladau.domain.evaluation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvEvaluationResponse {
    private String id;
    private String fileName;
    private String candidateName;
    private String targetRole;
    private String jobDescription;
    private Double totalScore;
    private Double hardSkillScore;
    private Double experienceScore;
    private Double atsScore;
    private String verdict;
    private String verdictNote;
    private Object rubrics;
    private Object cvStructured;
    private Object annotations;
    private String fileUrl;
    private String createdAt;
}
