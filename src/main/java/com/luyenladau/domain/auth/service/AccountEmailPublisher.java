package com.luyenladau.domain.auth.service;

import com.luyenladau.domain.auth.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Database outbox -> Kafka. A lease permits recovery after publish/consumer crashes. */
@Service @RequiredArgsConstructor
public class AccountEmailPublisher {
    private final AccountEmailJobRepository jobs;
    private final UserRepository users;
    private final KafkaTemplate<String, String> kafka;
    @Value("${app.mail.topic}") private String topic;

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
            // No addresses, passwords or recovery tokens enter Kafka.
            kafka.send(topic, owner.get().toString(), id + ":" + job.getRevision()).get(12, TimeUnit.SECONDS);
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
