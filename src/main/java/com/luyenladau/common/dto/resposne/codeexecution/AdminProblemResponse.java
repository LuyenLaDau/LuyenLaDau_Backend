package com.luyenladau.common.dto.resposne.codeexecution;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Admin-facing problem response — includes ALL test cases (including hidden)
 * and audit timestamps.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AdminProblemResponse {

    private Long id;
    private String status;
    private Long version;
    private String code;
    private String title;
    private String difficulty;
    private String category;
    private String description;
    private String acceptedRate;
    private String timeLimitDisplay;
    private Integer timeLimitSeconds;

    private List<ExampleItem> examples;
    private List<String> constraints;
    private Map<String, LanguageBoilerplate> languages;

    /** ALL test cases including hidden ones (admin view) */
    private List<TestCaseItem> testCases;

    private int testCaseCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExampleItem {
        private String input;
        private String output;
        private String explanation;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LanguageBoilerplate {
        private String label;
        private String filename;
        private String monacoLanguage;
        private String code;
        private String solutionCode;
        private String ioCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestCaseItem {
        private Long id;
        private String input;
        private String expectedOutput;
        private Boolean isHidden;
        private Integer orderIndex;
    }
}
