package com.luyenladau.common.dto.request.codeexecution;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProblemRequest {

    @NotBlank(message = "Problem code is required")
    @Size(max = 10, message = "Code must be at most 10 characters")
    private String code;

    @NotBlank(message = "Title is required")
    @Size(max = 200, message = "Title must be at most 200 characters")
    private String title;

    @NotBlank(message = "Difficulty is required")
    @Pattern(regexp = "^(EASY|MEDIUM|HARD)$", message = "Difficulty must be EASY, MEDIUM, or HARD")
    private String difficulty;

    @NotBlank(message = "Category is required")
    @Size(max = 100, message = "Category must be at most 100 characters")
    private String category;

    @NotBlank(message = "Description is required")
    private String description;

    /** Examples: [{input, output, explanation}] */
    private List<ExampleItem> examples;

    /** Constraints: ["constraint1", "constraint2"] */
    private List<String> constraints;

    /** Time limit in seconds (default 10) */
    @Min(value = 1, message = "Time limit must be at least 1 second")
    @Max(value = 60, message = "Time limit must be at most 60 seconds")
    private Integer timeLimitSeconds;

    /** Boilerplate code per language key */
    private Map<String, LanguageItem> languages;

    /** Test cases for this problem */
    @Valid
    private List<TestCaseItem> testCases;

    /** Display strings */
    private String acceptedRate;
    private String timeLimitDisplay;

    // ── Nested types ──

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
    public static class LanguageItem {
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
        @NotBlank(message = "Test case input is required")
        private String input;

        @NotBlank(message = "Expected output is required")
        private String expectedOutput;

        private Boolean isHidden;
        private Integer orderIndex;
    }
}
