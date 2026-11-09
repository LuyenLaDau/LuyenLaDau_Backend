package com.luyenladau.domain.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component @RequiredArgsConstructor
public class AccountEmailConsumer {
    private final AccountEmailDelivery delivery;

    @RabbitListener(queues="${app.mail.queue}", concurrency="${app.mail.consumer-concurrency:1}")
    public void receive(String payload) {
        String[] parts = payload.split(":", -1);
        if (parts.length != 2) throw new IllegalArgumentException("Invalid mail event");
        Long id = Long.valueOf(parts[0]);
        String revision = UUID.fromString(parts[1]).toString();
        delivery.deliver(id, revision);
    }
}
