package com.luyenladau.common.dto.request.questionbank;

import com.fasterxml.jackson.annotation.JsonAlias;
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
    private String category;
    private String domain;
    private String level;
    private String question;
    private String answer;

    @JsonAlias({"target_roles"})
    private List<String> targetRoles;

    private List<String> skills;
}
