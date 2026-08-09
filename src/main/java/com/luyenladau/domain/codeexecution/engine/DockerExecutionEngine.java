package com.luyenladau.domain.codeexecution.engine;

import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Docker-based execution engine implementation.
 *
 * <p>Phase 2 (current): Stub implementation that simulates execution.
 * Phase 3 will add real Docker container execution with full security constraints.</p>
 *
 * <p>Security constraints to be implemented in Phase 3:
 * <ul>
 *   <li>--network=none (no network access)</li>
 *   <li>CPU & memory limits (configurable via application.yml)</li>
 *   <li>--pids-limit (anti fork-bomb)</li>
 *   <li>Non-root user inside container</li>
 *   <li>Read-only filesystem except /workspace</li>
 *   <li>Hard timeout (kill container on exceeding time limit)</li>
 *   <li>Output size limit (prevent infinite print)</li>
 * </ul>
 * </p>
 */
@Component
@Slf4j
public class DockerExecutionEngine implements ExecutionEngine {

    @Override
    public ExecutionResult execute(SupportedLanguage language, String sourceCode, String stdin, int timeLimitSeconds) {
        log.info("DockerExecutionEngine.execute() called — language={}, timeLimitSec={}",
                language.getName(), timeLimitSeconds);
        log.info("Source code length: {} chars, stdin length: {} chars",
                sourceCode.length(), stdin != null ? stdin.length() : 0);

        // ──────────────────────────────────────────────────────────────────
        // STUB: Simulates execution for Phase 2.
        // In Phase 3, this will create a real Docker container using docker-java.
        // ──────────────────────────────────────────────────────────────────

        long startTime = System.currentTimeMillis();

        try {
            // Simulate execution delay
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        long executionTimeMs = System.currentTimeMillis() - startTime;

        return ExecutionResult.builder()
                .status(SubmissionStatus.SUCCESS)
                .stdout("[STUB] Code received successfully. Docker execution will be implemented in Phase 3.\n"
                        + "Language: " + language.getName() + "\n"
                        + "Code length: " + sourceCode.length() + " chars")
                .stderr("")
                .exitCode(0)
                .executionTimeMs(executionTimeMs)
                .build();
    }
}
