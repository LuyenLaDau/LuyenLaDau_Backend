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

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String code;

    @Size(max = 200, message = "Tiêu đề tối đa 200 ký tự.")
    @Pattern(regexp = "(?s).*\\S.*", message = "Vui lòng nhập tiêu đề bài tập.")
    private String title;

    @Pattern(regexp = "^(EASY|MEDIUM|HARD)$", message = "Độ khó không hợp lệ.")
    private String difficulty;

    @Size(max = 100, message = "Danh mục tối đa 100 ký tự.")
    @Pattern(regexp = "(?s).*\\S.*", message = "Vui lòng nhập danh mục.")
    private String category;

    @Pattern(regexp = "(?s).*\\S.*", message = "Vui lòng nhập mô tả bài tập.")
    private String description;

    private List<CreateProblemRequest.ExampleItem> examples;

    private List<String> constraints;

    @Min(value = 1, message = "Giới hạn thực thi tối thiểu 1 giây.")
    @Max(value = 60, message = "Giới hạn thực thi tối đa 60 giây.")
    private Integer timeLimitSeconds;

    @Size(min = 1, message = "Cần cấu hình ít nhất một ngôn ngữ lập trình.")
    private Map<@Pattern(regexp = "^(python|java|cpp|javascript|go)$", message = "Ngôn ngữ không được hỗ trợ.") String,
            @NotNull @Valid LanguageItem> languages;

    @Valid
    @Size(min = 1, message = "Cần ít nhất một ca kiểm thử.")
    private List<@NotNull TestCaseItem> testCases;

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String acceptedRate;
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String timeLimitDisplay;
}
