package com.luyenladau.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration @Slf4j
public class AccountMessagingConfig {
    @Bean NewTopic accountMailTopic(@Value("${app.mail.topic}") String name,
            @Value("${app.mail.partitions:3}") int partitions, @Value("${app.mail.replicas:1}") int replicas) {
        return TopicBuilder.name(name).partitions(partitions).replicas(replicas).build();
    }
    @Bean DefaultErrorHandler accountMailErrorHandler() {
        // SMTP retries live in the database. Infrastructure errors retry here briefly;
        // after recovery the outbox lease expires and republishes an uncompleted job.
        return new DefaultErrorHandler((record, error) -> log.error(
                "Mail event could not complete: partition={}, offset={}, error={}",
                record.partition(), record.offset(), error.getClass().getSimpleName()), new FixedBackOff(1000L, 2));
    }
}
