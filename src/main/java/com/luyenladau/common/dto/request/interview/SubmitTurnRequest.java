package com.luyenladau.common.dto.request.interview;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmitTurnRequest {
    @NotBlank(message = "Candidate answer must not be blank")
    private String candidateAnswer;
    @jakarta.validation.constraints.NotNull
    private java.util.UUID clientTurnId;
}
