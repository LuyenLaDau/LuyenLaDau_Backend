package com.luyenladau.domain.codeexecution.engine;

import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;

/**
 * Abstraction for code execution engines.
 *
 * <p>Implementations can use Docker (primary), remote sandboxes, or
 * third-party services like Judge0. Swapping implementations does NOT
 * require changes in the service layer.</p>
 */
public interface ExecutionEngine {

    /**
     * Execute the given source code in a sandboxed environment.
     *
     * @param language         the programming language
     * @param sourceCode       the source code to execute
     * @param stdin            standard input to feed to the program (nullable)
     * @param timeLimitSeconds maximum execution time in seconds
     * @return the execution result containing stdout, stderr, exit code, etc.
     */
    ExecutionResult execute(SupportedLanguage language, String sourceCode, String stdin, int timeLimitSeconds);
}
