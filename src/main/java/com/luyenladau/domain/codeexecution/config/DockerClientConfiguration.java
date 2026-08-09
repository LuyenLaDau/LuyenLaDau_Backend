package com.luyenladau.domain.codeexecution.config;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Creates and configures the DockerClient bean.
 * Auto-detects the Docker daemon on Windows (npipe) or Linux (unix socket).
 * Only active when code-execution.engine=docker.
 */
@Configuration
@ConditionalOnProperty(name = "code-execution.engine", havingValue = "docker", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class DockerClientConfiguration {

    private final DockerExecutionConfig executionConfig;

    @Bean
    public DockerClient dockerClient() {
        DefaultDockerClientConfig.Builder configBuilder = DefaultDockerClientConfig
                .createDefaultConfigBuilder();

        // Allow overriding Docker host via application.yml
        if (executionConfig.getHost() != null && !executionConfig.getHost().isBlank()) {
            configBuilder.withDockerHost(executionConfig.getHost());
        }
        // Otherwise, docker-java auto-detects:
        //   Windows: npipe:////./pipe/docker_engine
        //   Linux/Mac: unix:///var/run/docker.sock

        DefaultDockerClientConfig config = configBuilder.build();

        DockerHttpClient httpClient = new ApacheDockerHttpClient.Builder()
                .dockerHost(config.getDockerHost())
                .sslConfig(config.getSSLConfig())
                .maxConnections(100)
                .connectionTimeout(Duration.ofSeconds(30))
                .responseTimeout(Duration.ofSeconds(45))
                .build();

        DockerClient client = DockerClientImpl.getInstance(config, httpClient);

        // Verify connectivity
        try {
            var info = client.infoCmd().exec();
            log.info("Docker daemon connected: {}, OS: {}, Containers: {}",
                    info.getName(), info.getOperatingSystem(), info.getContainers());
        } catch (Exception e) {
            log.warn("Docker daemon not reachable at startup: {}. " +
                    "Code execution will fail until Docker is available.", e.getMessage());
        }

        return client;
    }
}
