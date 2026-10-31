package com.luyenladau.domain.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component @RequiredArgsConstructor
public class AccountEmailConsumer {
    private final AccountEmailDelivery delivery;

    @KafkaListener(topics="${app.mail.topic}", concurrency="${app.mail.consumer-concurrency:1}")
    public void receive(String payload) {
        String[] parts = payload.split(":", -1);
        if (parts.length != 2) throw new IllegalArgumentException("Invalid mail event");
        Long id = Long.valueOf(parts[0]);
        String revision = UUID.fromString(parts[1]).toString();
        delivery.deliver(id, revision);
    }
}
