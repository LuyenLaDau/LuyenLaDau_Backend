package com.luyenladau.domain.codeexecution.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for Judge0 code execution engine.
 * Binds code-execution.judge0.* from application.yml.
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "code-execution.judge0")
public class Judge0Config {

    /**
     * Judge0 API base URL (e.g., http://localhost:2358 for self-hosted).
     */
    private String apiUrl = "http://localhost:2358";

    /**
     * Authentication token for Judge0 API.
     * Required for RapidAPI; for self-hosted, configure Judge0 AUTHN_TOKEN with the same value.
     */
    private String authToken;

    /**
     * Maximum time in seconds to wait for Judge0 to return a result
     * when using synchronous mode (?wait=true).
     */
    private int waitTimeoutSeconds = 30;

    /**
     * Maximum output size in bytes (maps to Judge0's max_file_size parameter).
     */
    private int maxOutputBytes = 1_048_576;

    /**
     * Default CPU time limit in seconds for Judge0 submissions.
     */
    private int defaultCpuTimeLimit = 10;

    /** Maximum custom limit, kept in sync with the Judge0 server configuration. */
    private int maxCpuTimeLimit = 60;

    /**
     * Default memory limit in KB for Judge0 submissions.
     */
    private int defaultMemoryLimitKb = 256_000; // 256 MB

    /**
     * Whether to use base64 encoding for source code and stdin.
     * Recommended true for safety with special characters.
     */
    private boolean useBase64 = true;
}
