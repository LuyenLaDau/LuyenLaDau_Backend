package com.luyenladau.domain.codeexecution.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * REST client configuration for Judge0 API calls.
 * Only active when code-execution.engine=judge0.
 */
@Configuration
@ConditionalOnProperty(name = "code-execution.engine", havingValue = "judge0")
public class Judge0RestTemplateConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder, Judge0Config config) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(10))
                .setReadTimeout(Duration.ofSeconds(Math.max(config.getWaitTimeoutSeconds() + 5L,
                        config.getMaxCpuTimeLimit() * 2L + 15)))
                .build();
    }
}
