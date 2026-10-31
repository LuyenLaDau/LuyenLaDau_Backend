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
public class InterviewStartAiRequest {
    private String language;
    private String persona;

    @JsonProperty("target_role")
    private String targetRole;

    @JsonProperty("seniority_level")
    private String seniorityLevel;

    @JsonProperty("job_description")
    private String jobDescription;

    @JsonProperty("cv_summary")
    private String cvSummary;

    @JsonProperty("previous_questions")
    private java.util.List<String> previousQuestions;
}
