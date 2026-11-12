package com.luyenladau.common.dto.resposne.codeexecution;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Per-test-case result returned to the frontend after judging.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestCaseResult {

    private Long testCaseId;
    private Integer orderIndex;
    private boolean passed;
    private String verdict;
    private String input;
    private String expectedOutput;
    private String actualOutput;
    private Long executionTimeMs;
    private String errorMessage;
}
