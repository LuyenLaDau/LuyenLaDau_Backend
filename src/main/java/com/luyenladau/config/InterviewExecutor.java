package com.luyenladau.config;

@org.springframework.stereotype.Component
public class InterviewExecutor extends org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor {
    public InterviewExecutor() {
        setCorePoolSize(4);
        setMaxPoolSize(8);
        setQueueCapacity(24);
        setThreadNamePrefix("interview-stream-");
        setWaitForTasksToCompleteOnShutdown(false);
    }
}
