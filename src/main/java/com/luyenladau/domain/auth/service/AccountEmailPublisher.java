package com.luyenladau.domain.auth.service;

import com.luyenladau.domain.auth.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Database outbox -> RabbitMQ. A lease permits recovery after publish/consumer crashes. */
@Service @RequiredArgsConstructor
public class AccountEmailPublisher {
    private final AccountEmailJobRepository jobs;
    private final UserRepository users;
    private final RabbitTemplate rabbit;
    @Value("${app.mail.queue}") private String queue;

    @Transactional
    public void publish(Long id) {
        var owner = jobs.ownerId(id); if (owner.isEmpty()) return;
        if (users.findLockedById(owner.get()).isEmpty()) return;
        var job = jobs.findLockedById(id).orElse(null);
        Instant now = Instant.now();
        if (job == null || job.isFailed() || job.getNextAttemptAt().isAfter(now)
                || (job.getDispatchedUntil() != null && job.getDispatchedUntil().isAfter(now))) return;
        if (job.getRevision() == null) job.setRevision(UUID.randomUUID().toString());
        try {
            // No addresses, passwords or recovery tokens enter the broker.
            var message = MessageBuilder.withBody((id + ":" + job.getRevision()).getBytes(StandardCharsets.UTF_8))
                    .setContentType(MessageProperties.CONTENT_TYPE_TEXT_PLAIN)
                    .setContentEncoding(StandardCharsets.UTF_8.name())
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
            var correlation = new CorrelationData(UUID.randomUUID().toString());
            rabbit.send("", queue, message, correlation);
            var confirm = correlation.getFuture().get(12, TimeUnit.SECONDS);
            // A broker ACK alone also occurs for unroutable messages; check returns too.
            if (!confirm.isAck() || correlation.getReturned() != null) {
                throw new IllegalStateException("Mail event was not accepted by its queue");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt(); throw new IllegalStateException("Mail publish interrupted", error);
        } catch (Exception error) {
            // Roll back; the outbox remains eligible for the next polling cycle.
            throw new IllegalStateException("Mail broker unavailable", error);
        }
        job.setDispatchedUntil(Instant.now().plusSeconds(120));
        jobs.save(job);
    }
}
