package com.luyenladau.common.enums;

/**
 * Judge verdict for a submission against test cases.
 */
public enum Verdict {
    /** All test cases passed */
    ACCEPTED,
    /** Output didn't match expected for at least one test case */
    WRONG_ANSWER,
    /** Execution exceeded time limit */
    TIME_LIMIT_EXCEEDED,
    /** Program crashed at runtime (non-zero exit code) */
    RUNTIME_ERROR,
    /** Code failed to compile */
    COMPILE_ERROR,
    /** Internal system error during judging */
    SYSTEM_ERROR
}
