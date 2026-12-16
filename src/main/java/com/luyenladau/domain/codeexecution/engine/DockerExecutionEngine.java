package com.luyenladau.domain.codeexecution.engine;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.WaitContainerResultCallback;
import com.github.dockerjava.api.model.*;
import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.domain.codeexecution.config.DockerExecutionConfig;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Docker-based execution engine with full security sandboxing.
 *
 * <p>Security constraints applied to each container:</p>
 * <ul>
 *   <li>--network=none — no network access</li>
 *   <li>Memory limit — configurable (default 256MB)</li>
 *   <li>CPU limit — configurable (default 1 core)</li>
 *   <li>--pids-limit — anti fork-bomb (default 64)</li>
 *   <li>Non-root user (uid 1000) inside container</li>
 *   <li>Read-only root filesystem, tmpfs for /tmp, writable /workspace</li>
 *   <li>Hard timeout — kills container if exceeding time limit</li>
 *   <li>Output size truncation — prevents infinite output</li>
 *   <li>Dropped Linux capabilities — minimal privilege</li>
 *   <li>No-new-privileges security opt</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "code-execution.engine", havingValue = "docker", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class DockerExecutionEngine implements ExecutionEngine {

    private final DockerClient dockerClient;
    private final DockerExecutionConfig config;

    @Override
    public ExecutionResult execute(SupportedLanguage language, String sourceCode, String stdin, int timeLimitSeconds) {
        // Clamp timeout
        int timeout = Math.min(timeLimitSeconds, config.getMaxTimeoutSeconds());

        String containerId = null;
        long startTime = System.currentTimeMillis();

        try {
            // 1. Build the shell script that writes code to file and executes it
            String script = buildExecutionScript(language, sourceCode, stdin);

            // 2. Create container with full security constraints
            containerId = createSecureContainer(language, script, timeout);

            log.info("Container created: id={}, language={}, timeout={}s",
                    containerId.substring(0, 12), language.getName(), timeout);

            // 3. Start the container
            dockerClient.startContainerCmd(containerId).exec();

            // 4. Wait for completion (with timeout + buffer for container overhead)
            int waitTimeout = timeout + 2; // extra 2s for container startup overhead
            boolean completed = dockerClient.waitContainerCmd(containerId)
                    .exec(new WaitContainerResultCallback())
                    .awaitCompletion(waitTimeout, TimeUnit.SECONDS);

            long executionTimeMs = System.currentTimeMillis() - startTime;

            if (!completed) {
                // Timeout — force kill the container
                log.warn("Container {} timed out after {}s, killing", containerId.substring(0, 12), timeout);
                tryKillContainer(containerId);
                return ExecutionResult.builder()
                        .status(SubmissionStatus.TIMEOUT)
                        .stdout(collectLogs(containerId, true))
                        .stderr(collectLogs(containerId, false))
                        .exitCode(-1)
                        .executionTimeMs(executionTimeMs)
                        .errorMessage("Execution timed out after " + timeout + " seconds")
                        .build();
            }

            // 5. Collect results
            var inspectResponse = dockerClient.inspectContainerCmd(containerId).exec();
            Integer exitCode = inspectResponse.getState().getExitCode();

            String stdout = collectLogs(containerId, true);
            String stderr = collectLogs(containerId, false);

            // Truncate output if too large
            stdout = truncateOutput(stdout);
            stderr = truncateOutput(stderr);

            // 6. Determine status from exit code
            SubmissionStatus status;
            if (exitCode != null && exitCode == 0) {
                status = SubmissionStatus.SUCCESS;
            } else if (exitCode != null && exitCode == 137) {
                // SIGKILL — usually OOM killed or timeout
                status = SubmissionStatus.TIMEOUT;
            } else {
                status = SubmissionStatus.ERROR;
            }

            log.info("Container {} finished: exitCode={}, status={}, timeMs={}",
                    containerId.substring(0, 12), exitCode, status, executionTimeMs);

            return ExecutionResult.builder()
                    .status(status)
                    .stdout(stdout)
                    .stderr(stderr)
                    .exitCode(exitCode)
                    .executionTimeMs(executionTimeMs)
                    .build();

        } catch (Exception e) {
            long executionTimeMs = System.currentTimeMillis() - startTime;
            log.error("Docker execution error: {}", e.getMessage(), e);

            if (containerId != null) {
                tryKillContainer(containerId);
            }

            return ExecutionResult.builder()
                    .status(SubmissionStatus.ERROR)
                    .systemError(true)
                    .exitCode(-1)
                    .executionTimeMs(executionTimeMs)
                    .errorMessage("Execution service unavailable. Please try again.")
                    .build();
        } finally {
            // Always cleanup: remove the container
            if (containerId != null) {
                tryRemoveContainer(containerId);
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // Container Creation
    // ──────────────────────────────────────────────────────────────────────

    private String createSecureContainer(SupportedLanguage language, String script, int timeout) {
        long memoryBytes = (long) config.getMemoryLimitMb() * 1024 * 1024;
        // CPU period (100ms) and quota (cpu_count * 100ms)
        long cpuPeriod = 100_000L; // 100ms in microseconds
        long cpuQuota = (long) config.getCpuCount() * cpuPeriod;

        HostConfig hostConfig = HostConfig.newHostConfig()
                .withLogConfig(new LogConfig(LogConfig.LoggingType.JSON_FILE,
                        java.util.Map.of("max-size", "2m", "max-file", "1")))
                // Network isolation
                .withNetworkMode("none")
                // Memory limits (hard + swap = same to prevent swap usage)
                .withMemory(memoryBytes)
                .withMemorySwap(memoryBytes)
                // CPU limits
                .withCpuPeriod(cpuPeriod)
                .withCpuQuota(cpuQuota)
                // PID limit (anti fork-bomb)
                .withPidsLimit((long) config.getPidsLimit())
                // Read-only root filesystem
                .withReadonlyRootfs(true)
                // tmpfs for /tmp and /workspace (writable, memory-backed, owned by uid 1000)
                .withTmpFs(java.util.Map.of(
                        "/tmp", "rw,noexec,nosuid,size=64m,uid=1000,gid=1000",
                        config.getWorkspaceDir(), "rw,exec,nosuid,size=64m,uid=1000,gid=1000"
                ))
                // Drop all capabilities, add only the minimum
                .withCapDrop(Capability.ALL)
                // Prevent privilege escalation
                .withSecurityOpts(java.util.List.of("no-new-privileges"))
                // Auto-remove is NOT set — we remove manually after collecting logs
                ;

        // Build the command: use sh -c to execute our script
        // The script itself handles writing the source code file and running it
        String[] cmd = new String[]{"/bin/sh", "-c", script};

        CreateContainerResponse container = dockerClient.createContainerCmd(language.getDockerImage())
                .withHostConfig(hostConfig)
                .withCmd(cmd)
                // Run as non-root user (uid 1000)
                .withUser("1000")
                // Set working directory
                .withWorkingDir(config.getWorkspaceDir())
                // Disable stdin (we embed input in the script via heredoc)
                .withAttachStdin(false)
                .withAttachStdout(true)
                .withAttachStderr(true)
                // Stop timeout (if stop is called)
                .withStopTimeout(timeout)
                .exec();

        return container.getId();
    }

    // ──────────────────────────────────────────────────────────────────────
    // Script Building
    // ──────────────────────────────────────────────────────────────────────

    /**
     * Builds a shell script that:
     * Writes source and stdin as separate files, then redirects stdin for the whole
     * compile-and-run command. The caller enforces the container timeout.
     */
    String buildExecutionScript(SupportedLanguage language, String sourceCode, String stdin) {
        String fileName = getFileName(language);
        String filePath = config.getWorkspaceDir() + "/" + fileName;
        String inputPath = config.getWorkspaceDir() + "/stdin.txt";
        String execCommand = language.getExecutionCommand(shellQuote(filePath), shellQuote(config.getWorkspaceDir()));
        // Base64 keeps arbitrary source/input out of shell syntax and preserves exact bytes.
        // Redirect the entire compile-and-run group so Java/C++ receive stdin after compilation.
        return "set -e\n"
                + writeEncodedFile(filePath, sourceCode)
                + writeEncodedFile(inputPath, stdin != null ? stdin : "")
                + "( " + execCommand + " ) < " + shellQuote(inputPath) + "\n";
    }

    private String writeEncodedFile(String path, String content) {
        String encoded = Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8));
        return "printf '%s' '" + encoded + "' | base64 -d > " + shellQuote(path) + "\n";
    }

    private String shellQuote(String value) {
        return "'" + value.replace("'", "'\"'\"'") + "'";
    }

    /**
     * Get the appropriate file name for a given language.
     * Java requires the file name to match the public class name.
     */
    private String getFileName(SupportedLanguage language) {
        return switch (language) {
            case PYTHON -> "solution.py";
            case JAVASCRIPT -> "solution.js";
            case JAVA -> "Main.java";
            case CPP -> "solution.cpp";
            case GO -> "solution.go";
        };
    }

    // ──────────────────────────────────────────────────────────────────────
    // Log Collection
    // ──────────────────────────────────────────────────────────────────────

    /**
     * Collect stdout or stderr logs from a container.
     */
    private String collectLogs(String containerId, boolean stdout) {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();

        try {
            dockerClient.logContainerCmd(containerId)
                    .withStdOut(stdout)
                    .withStdErr(!stdout)
                    .withFollowStream(false)
                    .withTailAll()
                    .exec(new ResultCallback.Adapter<Frame>() {
                        @Override
                        public void onNext(Frame frame) {
                            if (frame.getPayload() != null && output.size() < config.getMaxOutputBytes()) {
                                int remaining = config.getMaxOutputBytes() - output.size();
                                output.write(frame.getPayload(), 0, Math.min(remaining, frame.getPayload().length));
                            }
                        }
                    })
                    .awaitCompletion(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while collecting logs for container {}", containerId.substring(0, 12));
        } catch (Exception e) {
            log.warn("Failed to collect logs for container {}: {}", containerId.substring(0, 12), e.getMessage());
        }

        return output.toString(StandardCharsets.UTF_8);
    }

    // ──────────────────────────────────────────────────────────────────────
    // Output Truncation
    // ──────────────────────────────────────────────────────────────────────

    String truncateOutput(String output) {
        if (output == null || output.isEmpty()) return "";
        int maxBytes = Math.max(0, config.getMaxOutputBytes());
        if (output.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return output;
        }
        int usedBytes = 0;
        int endIndex = 0;
        while (endIndex < output.length()) {
            int codePoint = output.codePointAt(endIndex);
            int charCount = Character.charCount(codePoint);
            int cpBytes = codePoint <= 0x7F ? 1
                    : codePoint <= 0x7FF ? 2
                    : codePoint <= 0xFFFF ? 3 : 4;
            if (usedBytes + cpBytes > maxBytes) {
                break;
            }
            usedBytes += cpBytes;
            endIndex += charCount;
        }
        return output.substring(0, endIndex);
    }

    // ──────────────────────────────────────────────────────────────────────
    // Container Cleanup
    // ──────────────────────────────────────────────────────────────────────

    private void tryKillContainer(String containerId) {
        try {
            dockerClient.killContainerCmd(containerId).exec();
            log.debug("Container {} killed", containerId.substring(0, 12));
        } catch (Exception e) {
            log.debug("Could not kill container {} (may already be stopped): {}",
                    containerId.substring(0, 12), e.getMessage());
        }
    }

    private void tryRemoveContainer(String containerId) {
        try {
            dockerClient.removeContainerCmd(containerId)
                    .withForce(true)
                    .withRemoveVolumes(true)
                    .exec();
            log.debug("Container {} removed", containerId.substring(0, 12));
        } catch (Exception e) {
            log.warn("Failed to remove container {}: {}", containerId.substring(0, 12), e.getMessage());
        }
    }
}
