package com.luyenladau.common.dto.request.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.luyenladau.common.enums.PersonaEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScenarioBRequest {

    @JsonProperty("original_question")
    private String originalQuestion;

    @JsonProperty("candidate_answer")
    private String candidateAnswer;

    @JsonProperty("persona")
    private PersonaEnum persona;

}
