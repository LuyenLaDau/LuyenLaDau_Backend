package com.luyenladau.common.dto.request.codeexecution;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Request DTO for updating an existing problem.
 * All fields are optional — only provided fields will be updated.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProblemRequest {

    @Size(max = 10, message = "Code must be at most 10 characters")
    private String code;

    @Size(max = 200, message = "Title must be at most 200 characters")
    private String title;

    @Pattern(regexp = "^(EASY|MEDIUM|HARD)$", message = "Difficulty must be EASY, MEDIUM, or HARD")
    private String difficulty;

    @Size(max = 100, message = "Category must be at most 100 characters")
    private String category;

    private String description;

    private List<CreateProblemRequest.ExampleItem> examples;

    private List<String> constraints;

    @Min(value = 1, message = "Time limit must be at least 1 second")
    @Max(value = 60, message = "Time limit must be at most 60 seconds")
    private Integer timeLimitSeconds;

    private Map<String, CreateProblemRequest.LanguageItem> languages;

    @Valid
    private List<CreateProblemRequest.TestCaseItem> testCases;

    private String acceptedRate;
    private String timeLimitDisplay;
}
