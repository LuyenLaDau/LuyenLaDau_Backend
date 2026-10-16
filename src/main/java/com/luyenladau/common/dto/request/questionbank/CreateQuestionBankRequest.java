package com.luyenladau.common.dto.request.questionbank;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateQuestionBankRequest {

    @NotBlank(message = "Category is required")
    private String category;

    private String domain;

    @NotBlank(message = "Level is required")
    private String level;

    @NotBlank(message = "Question is required")
    private String question;

    @NotBlank(message = "Answer is required")
    private String answer;

    @JsonAlias({"target_roles"})
    @Builder.Default
    private List<String> targetRoles = new ArrayList<>();

    @Builder.Default
    private List<String> skills = new ArrayList<>();
}
