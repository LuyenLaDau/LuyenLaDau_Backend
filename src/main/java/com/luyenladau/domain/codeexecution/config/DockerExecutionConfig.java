package com.luyenladau.domain.codeexecution.config;

import lombok.Data;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Binds the code-execution.docker.* properties from application.yml.
 * All resource limits for Docker containers are configured here.
 * Only active when code-execution.engine=docker.
 */
@Data
@Configuration
@ConditionalOnProperty(name = "code-execution.engine", havingValue = "docker", matchIfMissing = true)
@ConfigurationProperties(prefix = "code-execution.docker")
public class DockerExecutionConfig {

    /** Memory limit per container in MB */
    private int memoryLimitMb = 256;

    /** CPU count per container */
    private int cpuCount = 1;

    /** PID limit per container (anti fork-bomb) */
    private int pidsLimit = 64;

    /** Default execution timeout in seconds */
    private int defaultTimeoutSeconds = 10;

    /** Maximum allowed timeout in seconds */
    private int maxTimeoutSeconds = 30;

    /** Maximum output size in bytes (stdout + stderr) */
    private int maxOutputBytes = 1_048_576; // 1 MB

    /** Working directory inside the container */
    private String workspaceDir = "/workspace";

    /** Docker daemon host (auto-detected if not set) */
    private String host;
}
