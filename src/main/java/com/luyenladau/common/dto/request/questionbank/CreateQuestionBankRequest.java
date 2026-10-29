package com.luyenladau.common.dto.request.questionbank;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
    @Size(max = 100)
    private String category;

    @Size(max = 100)
    private String domain;

    @NotBlank(message = "Level is required")
    @Size(max = 30)
    private String level;

    @NotBlank(message = "Question is required")
    private String question;

    @NotBlank(message = "Answer is required")
    private String answer;

    @JsonAlias({"target_roles"})
    @Builder.Default
    private List<@NotBlank String> targetRoles = new ArrayList<>();

    @Builder.Default
    private List<@NotBlank String> skills = new ArrayList<>();
}
