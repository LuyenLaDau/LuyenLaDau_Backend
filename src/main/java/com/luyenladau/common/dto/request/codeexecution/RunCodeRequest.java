package com.luyenladau.common.dto.request.codeexecution;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for "Run Code" — sandbox execution with custom input.
 * Does NOT judge against test cases.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RunCodeRequest {

    /** Set by the controller from @PathVariable — not sent in the request body */
    private Long problemId;

    @NotBlank(message = "Language is required")
    private String language;

    @NotBlank(message = "Code is required")
    @Size(max = 65536, message = "Code must not exceed 64KB")
    private String code;

    /** Custom stdin input for sandbox run (optional) */
    @Size(max = 10240, message = "Standard input must not exceed 10KB")
    private String stdin;
}
