package com.luyenladau.common.dto.resposne.codeexecution;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response for problem detail — includes visible test cases and boilerplate code.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProblemResponse {

    private Long id;
    private String status;
    private String code;
    private String title;
    private String difficulty;
    private String category;
    private String description;
    private String acceptedRate;
    private String timeLimitDisplay;
    private Integer timeLimitSeconds;

    /** Parsed from JSON */
    private List<ExampleItem> examples;
    private List<String> constraints;

    /** Language key → boilerplate info */
    private java.util.Map<String, LanguageBoilerplate> languages;

    /** Only visible test cases (hidden ones are not sent to frontend) */
    private List<TestCaseItem> testCases;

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
        /** Full code (kept for backward compatibility) */
        private String code;
        /** Function signature only — displayed in editor for user to fill in */
        private String solutionCode;
        /** I/O wrapper code with {{SOLUTION}} placeholder — used to assemble full code */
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
        private Integer orderIndex;
    }
}
