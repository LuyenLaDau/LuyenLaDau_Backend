package com.luyenladau.common.dto.resposne.codeexecution;

import com.luyenladau.common.enums.SubmissionStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SubmissionResponse {

    private String id;
    private String language;
    private SubmissionStatus status;

    // Input (only returned on detail view, not in list)
    private String code;
    private String stdin;
    private Integer timeLimitSeconds;

    // Execution results
    private String stdout;
    private String stderr;
    private Integer exitCode;
    private Long executionTimeMs;
    private String errorMessage;

    // Timestamps
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
