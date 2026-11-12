package com.luyenladau.domain.codeexecution.model;

import com.luyenladau.common.enums.SubmissionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Internal model representing the result of a code execution.
 * This is NOT a JPA entity — it's used to transfer results from the
 * ExecutionEngine back to the service layer.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionResult {

    private SubmissionStatus status;
    private String stdout;
    private String stderr;
    private Integer exitCode;
    private Long executionTimeMs;
    private String errorMessage;

    /** Infrastructure failure, distinct from an error in the submitted program. */
    private boolean systemError;

    /** Engine positively identified a runtime failure; stderr is not a compiler signal. */
    private boolean runtimeError;
}
