package com.luyenladau.common.dto.request.questionbank;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateQuestionBankRequest {
    @jakarta.validation.constraints.PositiveOrZero private Long version;
    @Pattern(regexp = "(?s).*\\S.*", message = "Category must not be blank")
    @Size(max = 100)
    private String category;
    @Size(max = 100)
    private String domain;
    @Pattern(regexp = "(?s).*\\S.*", message = "Level must not be blank")
    @Size(max = 30)
    private String level;
    @Pattern(regexp = "(?s).*\\S.*", message = "Question must not be blank")
    @Size(max = 12000)
    private String question;
    @Pattern(regexp = "(?s).*\\S.*", message = "Answer must not be blank")
    @Size(max = 50000)
    private String answer;

    @JsonAlias({"target_roles"})
    private List<@NotBlank String> targetRoles;

    private List<@NotBlank String> skills;
}
