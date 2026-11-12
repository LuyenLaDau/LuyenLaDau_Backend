package com.luyenladau.config;

import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

@Configuration
public class AccountMessagingConfig {
    @Bean Queue accountMailQueue(@Value("${app.mail.queue}") String name) {
        // The default exchange routes directly to this durable queue by name.
        return new Queue(name, true);
    }
}
