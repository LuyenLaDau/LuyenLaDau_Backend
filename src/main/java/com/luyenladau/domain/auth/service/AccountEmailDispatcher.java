package com.luyenladau.domain.auth.service;

import com.luyenladau.domain.auth.repository.AccountEmailJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import java.time.Instant;

@Component @EnableScheduling @RequiredArgsConstructor @Slf4j
public class AccountEmailDispatcher {
    private final AccountEmailJobRepository jobs;
    private final AccountEmailPublisher publisher;
    private final AccountMailService mail;
    @Scheduled(fixedDelayString="${app.mail.poll-ms:5000}")
    public void dispatch() {
        if (!mail.ready()) return;
        for (Long id : jobs.readyIds(Instant.now(), PageRequest.of(0, 10))) {
            try { publisher.publish(id); }
            catch (RuntimeException error) { log.warn("Account email job {} could not complete ({})", id, error.getClass().getSimpleName()); }
        }
    }
}
