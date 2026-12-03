package com.luyenladau.domain.interview;

import com.luyenladau.domain.interview.entity.*;
import com.luyenladau.domain.interview.enums.SessionStatus;
import com.luyenladau.domain.interview.repository.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.common.enums.Role;
import com.luyenladau.common.enums.AuthProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import java.math.BigDecimal;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties={"spring.datasource.url=jdbc:h2:mem:interview_attempts;MODE=PostgreSQL", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=InterviewAttemptsPersistenceTest.Config.class)
class InterviewAttemptsPersistenceTest {
    @Configuration @EntityScan("com.luyenladau.domain") @EnableJpaRepositories(basePackageClasses=InterviewSessionRepository.class)
    static class Config {}
    @Autowired TestEntityManager em;
    @Autowired InterviewSessionRepository sessions;
    @Autowired SessionFeedbackRepository feedback;

    @Test void trialSessionCanReferenceExistingDetachedPersonaWithoutUpdatingTheCatalog() {
        var persona = em.persistAndFlush(Persona.builder().code("TRIAL_LEAD").name("Original name").build());
        Integer personaId = persona.getId();
        em.clear(); // Production has no Open EntityManager in View across repository calls.
        persona.setName("Detached stale value");

        var session = sessions.saveAndFlush(InterviewSession.builder().guestId(java.util.UUID.randomUUID())
                .startRequestId(java.util.UUID.randomUUID()).persona(persona).targetRole("Backend").build());
        var sessionId = session.getId();
        em.clear();
        assertEquals(personaId, sessions.findById(sessionId).orElseThrow().getPersona().getId());
        assertEquals("Original name", em.find(Persona.class, personaId).getName());
        em.clear();
        session.setTargetRole("Updated role");
        sessions.saveAndFlush(session);
        em.clear();
        assertEquals("Updated role", sessions.findById(sessionId).orElseThrow().getTargetRole());
        assertEquals("Original name", em.find(Persona.class, personaId).getName());
    }

    @Test void paginatedSummaryIncludesOnlyOwnerAndActualFeedbackWithoutDuplicatingRetrySource() {
        var owner = em.persist(User.builder().username("owner").email("owner@example.test").role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        var other = em.persist(User.builder().username("other").email("other@example.test").role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        var persona = em.persist(Persona.builder().code("STRICT_TECH_LEAD").name("Tech Lead").build());
        var old = sessions.save(InterviewSession.builder().userId(owner.getId()).persona(persona).status(SessionStatus.COMPLETED)
                .startedAt(Instant.now().minusSeconds(3600)).targetRole("Backend").build());
        feedback.save(SessionFeedback.builder().session(old).overallScore(BigDecimal.ZERO).build());
        var retry = sessions.save(InterviewSession.builder().userId(owner.getId()).persona(persona).retryOfSessionId(old.getId()).targetRole("Backend").build());
        sessions.save(InterviewSession.builder().userId(other.getId()).persona(persona).targetRole("Private foreign role").build());
        em.flush(); em.clear();
        var first = sessions.findAttempts(owner.getId(), PageRequest.of(0, 1));
        assertEquals(2, first.getTotalElements()); assertEquals(2, first.getTotalPages());
        assertEquals(retry.getId(), first.getContent().getFirst().sessionId());
        assertEquals(old.getId(), first.getContent().getFirst().retryOfSessionId());
        assertNull(first.getContent().getFirst().overallScore());
        var second = sessions.findAttempts(owner.getId(), PageRequest.of(1, 1));
        assertEquals(old.getId(), second.getContent().getFirst().sessionId());
        assertEquals(0, second.getContent().getFirst().overallScore().compareTo(BigDecimal.ZERO));
        assertEquals("Tech Lead", second.getContent().getFirst().personaName());
        assertEquals(1, feedback.count());
        var current = org.mockito.Mockito.mock(com.luyenladau.domain.auth.service.CurrentUserService.class);
        org.mockito.Mockito.when(current.requireId()).thenReturn(owner.getId());
        var service = new com.luyenladau.domain.interview.service.InterviewService(sessions, null, null, null, null, current, null, null);
        var grouped = service.getAttemptGroups(0, 1);
        assertEquals(1, grouped.getTotalElements()); assertEquals(1, grouped.getTotalPages());
        assertEquals(old.getId(), grouped.getContent().getFirst().original().sessionId());
        assertEquals(0, grouped.getContent().getFirst().original().overallScore().compareTo(BigDecimal.ZERO));
        assertEquals(retry.getId(), grouped.getContent().getFirst().retries().getFirst().sessionId());
    }
}
