package com.luyenladau.domain.codeexecution.engine;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.domain.codeexecution.config.Judge0Config;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Judge0-based execution engine.
 *
 * <p>Calls the Judge0 CE REST API (self-hosted or cloud) to execute code
 * in a sandboxed environment. Judge0 handles all container management,
 * security constraints, and resource limits internally.</p>
 *
 * <p>Activated when: code-execution.engine=judge0</p>
 */
@Component
@ConditionalOnProperty(name = "code-execution.engine", havingValue = "judge0")
@RequiredArgsConstructor
@Slf4j
public class Judge0ExecutionEngine implements ExecutionEngine {

    private final Judge0Config config;
    private final RestTemplate restTemplate;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Override
    public ExecutionResult execute(SupportedLanguage language, String sourceCode, String stdin, int timeLimitSeconds) {
        long startTime = System.currentTimeMillis();

        try {
            // 1. Build the request payload as a Map
            Map<String, Object> judge0Request = buildRequest(language, sourceCode, stdin, timeLimitSeconds);

            // 2. Manually serialize to JSON string to bypass RestTemplate converter issues
            String jsonBody = objectMapper.writeValueAsString(judge0Request);

            // 3. Set up HTTP headers
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (config.getAuthToken() != null && !config.getAuthToken().isBlank()) {
                headers.set("X-Auth-Token", config.getAuthToken());
            }

            // Send raw JSON string — avoids any message converter serialization issues
            HttpEntity<String> entity = new HttpEntity<>(jsonBody, headers);

            // Queue execution on Judge0's worker. wait=true executes inside the
            // API container and would require that container to be privileged.
            String url = String.format("%s/submissions?base64_encoded=%s&wait=false",
                    config.getApiUrl(), config.isUseBase64());

            log.info("Calling Judge0 API: language={} (id={}), timeout={}s, url={}",
                    language.getName(), language.getJudge0LanguageId(), timeLimitSeconds, config.getApiUrl());

            ResponseEntity<Judge0SubmissionResponse> response = restTemplate.exchange(
                    url, HttpMethod.POST, entity, Judge0SubmissionResponse.class);

            Judge0SubmissionResponse result = response.getBody();
            if (result == null) throw new IllegalStateException("Judge0 returned an empty response");
            if (result.getStatus() == null || result.getStatus().getId() <= 2) {
                if (result.getToken() == null) throw new IllegalStateException("Judge0 returned no job token");
                // Canonical UUIDs keep a returned token inside this API's path.
                String token = UUID.fromString(result.getToken()).toString();
                long allowedSeconds = Math.max(config.getWaitTimeoutSeconds(),
                        ((Number) judge0Request.get("wall_time_limit")).longValue() + 15);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(allowedSeconds);
                // exit_code is not included in Judge0's default response fields.
                String pollUrl = String.format("%s/submissions/%s?base64_encoded=%s&fields=status,stdout,stderr,compile_output,time,memory,exit_code",
                        config.getApiUrl(), token, config.isUseBase64());
                do {
                    if (System.nanoTime() >= deadline) throw new IllegalStateException("Judge0 result deadline exceeded");
                    result = restTemplate.exchange(pollUrl, HttpMethod.GET,
                            new HttpEntity<Void>(headers), Judge0SubmissionResponse.class).getBody();
                    if (result == null || result.getStatus() == null) {
                        throw new IllegalStateException("Judge0 returned no execution status");
                    }
                    if (result.getStatus().getId() > 2) break;
                    Thread.sleep(250);
                } while (true);
            }
            return mapResponse(result, System.currentTimeMillis() - startTime);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ExecutionResult.builder().status(SubmissionStatus.ERROR).systemError(true)
                    .exitCode(-1).executionTimeMs(System.currentTimeMillis() - startTime)
                    .errorMessage("Execution service unavailable. Please try again.").build();

        } catch (Exception e) {
            long executionTimeMs = System.currentTimeMillis() - startTime;
            log.error("Judge0 execution error: {}", e.getMessage(), e);

            return ExecutionResult.builder()
                    .status(SubmissionStatus.ERROR)
                    .systemError(true)
                    .exitCode(-1)
                    .executionTimeMs(executionTimeMs)
                    .errorMessage("Execution service unavailable. Please try again.")
                    .build();
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // Request Building
    // ──────────────────────────────────────────────────────────────────────

    private Map<String, Object> buildRequest(SupportedLanguage language, String sourceCode,
                                               String stdin, int timeLimitSeconds) {
        Map<String, Object> request = new HashMap<>();
        request.put("language_id", language.getJudge0LanguageId());
        int cpuTimeLimit = Math.max(1, Math.min(timeLimitSeconds, Math.min(60, config.getMaxCpuTimeLimit())));
        request.put("cpu_time_limit", cpuTimeLimit);
        request.put("wall_time_limit", cpuTimeLimit * 2);
        request.put("memory_limit", config.getDefaultMemoryLimitKb());
        request.put("max_file_size", Math.max(1, config.getMaxOutputBytes() / 1024));
        request.put("enable_network", false);

        if (config.isUseBase64()) {
            request.put("source_code", encodeBase64(sourceCode));
            if (stdin != null) {
                request.put("stdin", encodeBase64(stdin));
            }
        } else {
            request.put("source_code", sourceCode);
            if (stdin != null) {
                request.put("stdin", stdin);
            }
        }

        return request;
    }

    // ──────────────────────────────────────────────────────────────────────
    // Response Mapping
    // ──────────────────────────────────────────────────────────────────────

    private ExecutionResult mapResponse(Judge0SubmissionResponse response, long executionTimeMs) {
        // Decode base64 outputs if needed
        String stdout = config.isUseBase64() ? decodeBase64(response.getStdout()) : response.getStdout();
        String stderr = config.isUseBase64() ? decodeBase64(response.getStderr()) : response.getStderr();
        String compileOutput = config.isUseBase64() ? decodeBase64(response.getCompileOutput()) : response.getCompileOutput();

        // Combine stderr and compile output
        String fullStderr = buildFullStderr(stderr, compileOutput);

        // Map Judge0 status ID to our SubmissionStatus
        SubmissionStatus status = mapStatus(response.getStatus());
        boolean systemError = response.getStatus() == null || switch (response.getStatus().getId()) {
            case 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14 -> false;
            default -> true;
        };

        // Parse execution time from Judge0 (returns as string like "0.01")
        if (response.getTime() != null) {
            try {
                executionTimeMs = (long) (Double.parseDouble(response.getTime()) * 1000);
            } catch (NumberFormatException e) {
                // Keep our measured time
            }
        }

        log.info("Judge0 result: statusId={}, statusDesc={}, time={}, memory={}KB",
                response.getStatus() != null ? response.getStatus().getId() : "null",
                response.getStatus() != null ? response.getStatus().getDescription() : "null",
                response.getTime(), response.getMemory());

        return ExecutionResult.builder()
                .status(status)
                .systemError(systemError)
                .runtimeError(response.getStatus() != null && switch (response.getStatus().getId()) {
                    case 7, 8, 9, 10, 11, 12, 14 -> true;
                    default -> false;
                })
                .stdout(!systemError && stdout != null ? stdout : "")
                .stderr(systemError ? "" : fullStderr)
                .exitCode(response.getExitCode())
                .executionTimeMs(executionTimeMs)
                .errorMessage(systemError
                        ? "Execution service unavailable. Please try again."
                        : status == SubmissionStatus.ERROR || status == SubmissionStatus.COMPILE_ERROR ? fullStderr : null)
                .build();
    }

    /**
     * Map Judge0 status to our SubmissionStatus.
     *
     * Judge0 status IDs:
     *  1 = In Queue, 2 = Processing, 3 = Accepted,
     *  4 = Wrong Answer, 5 = Time Limit Exceeded,
     *  6 = Compilation Error, 7-12 = Runtime Errors,
     *  13 = Internal Error, 14 = Exec Format Error
     */
    private SubmissionStatus mapStatus(Judge0Status status) {
        if (status == null) return SubmissionStatus.ERROR;

        return switch (status.getId()) {
            case 3 -> SubmissionStatus.SUCCESS;
            case 5 -> SubmissionStatus.TIMEOUT;
            case 6 -> SubmissionStatus.COMPILE_ERROR;
            // Unfinished, internal, unknown and program errors are distinguished by systemError.
            default -> SubmissionStatus.ERROR;
        };
    }

    private String buildFullStderr(String stderr, String compileOutput) {
        StringBuilder sb = new StringBuilder();
        if (compileOutput != null && !compileOutput.isBlank()) {
            sb.append(compileOutput);
        }
        if (stderr != null && !stderr.isBlank()) {
            if (!sb.isEmpty()) sb.append("\n");
            sb.append(stderr);
        }
        return sb.toString();
    }

    // ──────────────────────────────────────────────────────────────────────
    // Base64 Helpers
    // ──────────────────────────────────────────────────────────────────────

    private String encodeBase64(String input) {
        if (input == null) return null;
        return Base64.getEncoder().encodeToString(input.getBytes(StandardCharsets.UTF_8));
    }

    private String decodeBase64(String input) {
        if (input == null || input.isBlank()) return null;
        try {
            // Use MIME decoder to handle line breaks in Judge0's base64 output
            return new String(Base64.getMimeDecoder().decode(input), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            // Not valid base64, return as-is
            return input;
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // Judge0 API DTOs (inner classes)
    // ──────────────────────────────────────────────────────────────────────


    @Data
    static class Judge0SubmissionResponse {
        private String token;

        @JsonProperty("source_code")
        private String sourceCode;

        private String stdout;
        private String stderr;

        @JsonProperty("compile_output")
        private String compileOutput;

        private String message;
        private Judge0Status status;
        private String time;
        private Integer memory;

        @JsonProperty("exit_code")
        private Integer exitCode;
    }

    @Data
    static class Judge0Status {
        private int id;
        private String description;
    }
}
