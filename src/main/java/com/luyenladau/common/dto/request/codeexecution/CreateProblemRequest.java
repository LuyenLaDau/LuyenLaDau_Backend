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

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String code;

    @NotBlank(message = "Vui lòng nhập tiêu đề bài tập.")
    @Size(max = 200, message = "Tiêu đề tối đa 200 ký tự.")
    private String title;

    @NotBlank(message = "Vui lòng chọn độ khó.")
    @Pattern(regexp = "^(EASY|MEDIUM|HARD)$", message = "Độ khó không hợp lệ.")
    private String difficulty;

    @NotBlank(message = "Vui lòng nhập danh mục.")
    @Size(max = 100, message = "Danh mục tối đa 100 ký tự.")
    private String category;

    @NotBlank(message = "Vui lòng nhập mô tả bài tập.")
    private String description;

    /** Examples: [{input, output, explanation}] */
    private List<ExampleItem> examples;

    /** Constraints: ["constraint1", "constraint2"] */
    private List<String> constraints;

    /** Time limit in seconds (default 10) */
    @Min(value = 1, message = "Giới hạn thực thi tối thiểu 1 giây.")
    @Max(value = 60, message = "Giới hạn thực thi tối đa 60 giây.")
    private Integer timeLimitSeconds;

    /** Boilerplate code per language key */
    @NotEmpty(message = "Cần cấu hình ít nhất một ngôn ngữ lập trình.")
    private Map<@Pattern(regexp = "^(python|java|cpp|javascript|go)$", message = "Ngôn ngữ không được hỗ trợ.") String,
            @NotNull @Valid LanguageItem> languages;

    /** Test cases for this problem */
    @Valid
    @NotEmpty(message = "Cần ít nhất một ca kiểm thử.")
    private List<@NotNull TestCaseItem> testCases;

    /** Display strings */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String acceptedRate;
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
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
        @NotBlank(message = "Vui lòng nhập tên ngôn ngữ.")
        private String label;
        @NotBlank(message = "Vui lòng nhập tên tệp mã nguồn.")
        private String filename;
        @NotBlank(message = "Vui lòng cấu hình ngôn ngữ cho trình soạn thảo.")
        private String monacoLanguage;
        @NotBlank(message = "Vui lòng nhập mã nguồn khởi đầu.")
        @Size(max = 65536, message = "Mã nguồn khởi đầu tối đa 65.536 ký tự.")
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

        @NotNull(message = "Cần cung cấp đầu ra mong đợi; dùng chuỗi rỗng nếu không có đầu ra.")
        private String expectedOutput;

        private Boolean isHidden;
        private Integer orderIndex;
    }
}
