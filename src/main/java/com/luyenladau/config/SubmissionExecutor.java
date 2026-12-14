package com.luyenladau.config;

@org.springframework.stereotype.Component
public class SubmissionExecutor extends org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor {
    public SubmissionExecutor() {
        setCorePoolSize(2);
        setMaxPoolSize(4);
        setQueueCapacity(16);
        setThreadNamePrefix("submission-");
        setWaitForTasksToCompleteOnShutdown(true);
        setAwaitTerminationSeconds(65);
    }
}
