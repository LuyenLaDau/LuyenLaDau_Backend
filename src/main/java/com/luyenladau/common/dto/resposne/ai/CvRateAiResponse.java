package com.luyenladau.common.dto.resposne.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
@JsonIgnoreProperties(ignoreUnknown = true)
public class CvRateAiResponse {

    private String status;
    private CvRateData data;
    private String message;
    @JsonProperty("error_code")
    private String errorCode;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CvRateData {
        private String id;

        @JsonProperty("file_name")
        private String fileName;

        @JsonProperty("target_role")
        private String targetRole;

        @JsonProperty("total_score")
        private Double totalScore;

        @JsonProperty("hard_skill_score")
        private Double hardSkillScore;

        @JsonProperty("experience_score")
        private Double experienceScore;

        @JsonProperty("ats_score")
        private Double atsScore;

        private String verdict;

        @JsonProperty("verdict_note")
        private String verdictNote;

        private List<RubricItem> rubrics;
        private List<AnnotationItem> annotations;

        @JsonProperty("cv_structured")
        private Object cvStructured;

        @JsonProperty("created_at")
        private String createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RubricItem {
        private String name;
        private Double score;

        @JsonProperty("max_score")
        private Double maxScore;

        private String status;
        private String feedback;

        @JsonProperty("maxScore")
        public Double getMaxScoreCamelCase() {
            return maxScore != null ? maxScore : 20.0;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AnnotationItem {
        @JsonProperty("target_bullet_id")
        private String targetBulletId;

        @JsonProperty("target_phrase")
        private String targetPhrase;

        @JsonProperty("annotation_type")
        private String annotationType;

        private String sentiment;

        @JsonProperty("replacement_text")
        private String replacementText;

        private String comment;

        @JsonProperty("targetBulletId")
        public String getTargetBulletIdCamelCase() {
            return targetBulletId;
        }

        @JsonProperty("targetPhrase")
        public String getTargetPhraseCamelCase() {
            return targetPhrase;
        }

        @JsonProperty("annotationType")
        public String getAnnotationTypeCamelCase() {
            return annotationType;
        }

        @JsonProperty("replacementText")
        public String getReplacementTextCamelCase() {
            return replacementText;
        }
    }
}
