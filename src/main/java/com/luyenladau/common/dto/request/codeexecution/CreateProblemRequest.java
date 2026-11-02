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
    @Pattern(regexp = "^(DRAFT|PUBLISHED)$") private String status;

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
    @NotEmpty(message = "At least one programming language is required")
    private Map<@Pattern(regexp = "^(python|java|cpp|javascript|go)$", message = "Unsupported language key") String,
            @NotNull @Valid LanguageItem> languages;

    /** Test cases for this problem */
    @Valid
    @NotEmpty(message = "At least one test case is required")
    private List<@NotNull TestCaseItem> testCases;

    /** Display strings */
    @Size(max = 20)
    private String acceptedRate;
    @Size(max = 20)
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
        @NotBlank
        private String label;
        @NotBlank
        private String filename;
        @NotBlank
        private String monacoLanguage;
        @NotBlank
        @Size(max = 65536)
        private String code;
        private String solutionCode;
        private String ioCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestCaseItem {
        private String input;

        @NotNull(message = "Expected output is required (use an empty string for no output)")
        private String expectedOutput;

        private Boolean isHidden;
        private Integer orderIndex;
    }
}
