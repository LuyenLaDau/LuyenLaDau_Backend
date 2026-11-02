package com.luyenladau.common.dto.request.codeexecution;

import com.luyenladau.common.dto.request.codeexecution.CreateProblemRequest.LanguageItem;
import com.luyenladau.common.dto.request.codeexecution.CreateProblemRequest.TestCaseItem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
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
    @jakarta.validation.constraints.PositiveOrZero private Long version;

    @Size(max = 10, message = "Code must be at most 10 characters")
    @Pattern(regexp = "(?s).*\\S.*", message = "Code must not be blank")
    private String code;

    @Size(max = 200, message = "Title must be at most 200 characters")
    @Pattern(regexp = "(?s).*\\S.*", message = "Title must not be blank")
    private String title;

    @Pattern(regexp = "^(EASY|MEDIUM|HARD)$", message = "Difficulty must be EASY, MEDIUM, or HARD")
    private String difficulty;

    @Size(max = 100, message = "Category must be at most 100 characters")
    @Pattern(regexp = "(?s).*\\S.*", message = "Category must not be blank")
    private String category;

    @Pattern(regexp = "(?s).*\\S.*", message = "Description must not be blank")
    private String description;

    private List<CreateProblemRequest.ExampleItem> examples;

    private List<String> constraints;

    @Min(value = 1, message = "Time limit must be at least 1 second")
    @Max(value = 60, message = "Time limit must be at most 60 seconds")
    private Integer timeLimitSeconds;

    @Size(min = 1, message = "At least one programming language is required")
    private Map<@Pattern(regexp = "^(python|java|cpp|javascript|go)$", message = "Unsupported language key") String,
            @NotNull @Valid LanguageItem> languages;

    @Valid
    @Size(min = 1, message = "At least one test case is required")
    private List<@NotNull TestCaseItem> testCases;

    @Size(max = 20)
    private String acceptedRate;
    @Size(max = 20)
    private String timeLimitDisplay;
}
