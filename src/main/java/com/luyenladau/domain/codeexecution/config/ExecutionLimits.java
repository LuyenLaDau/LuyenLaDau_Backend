package com.luyenladau.domain.codeexecution.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Shared limits for admin validation and the admin form. */
@Component
public class ExecutionLimits {
    private final int maximumTimeLimitSeconds;

    public ExecutionLimits(@Value("${code-execution.engine:judge0}") String engine,
                           @Value("${code-execution.judge0.max-cpu-time-limit:60}") int judge0Max,
                           @Value("${code-execution.docker.max-timeout-seconds:60}") int dockerMax) {
        maximumTimeLimitSeconds = Math.max(1, Math.min(60, "docker".equals(engine) ? dockerMax : judge0Max));
    }

    public int getMaximumTimeLimitSeconds() {
        return maximumTimeLimitSeconds;
    }
}
