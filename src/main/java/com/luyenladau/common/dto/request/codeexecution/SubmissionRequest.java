package com.luyenladau.common.dto.request.codeexecution;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmissionRequest {

    @NotBlank(message = "Language is required")
    private String language;

    @NotBlank(message = "Code is required")
    @Size(max = 65536, message = "Code must not exceed 64KB")
    private String code;

    @Size(max = 10240, message = "Standard input must not exceed 10KB")
    private String stdin;

    /**
     * Time limit in seconds (1–30). Defaults to 10 if not provided.
     */
    @Builder.Default
    private Integer timeLimitSeconds = 10;
}
