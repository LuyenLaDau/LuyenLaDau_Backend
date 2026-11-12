package com.luyenladau.domain.questionbank;

import com.luyenladau.common.enums.ContentStatus;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.admin.service.AdminAuditService;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.questionbank.entity.*;
import com.luyenladau.domain.questionbank.entity.SavedQuestion.StudyStatus;
import com.luyenladau.domain.questionbank.repository.*;
import com.luyenladau.domain.questionbank.service.*;
import com.luyenladau.domain.questionbank.service.SavedQuestionService.SaveRequest;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(properties = {"spring.datasource.url=jdbc:h2:mem:savedquestions;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.jpa.hibernate.ddl-auto=create-drop", "logging.level.root=WARN"}, showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = SavedQuestionPersistenceTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SavedQuestionPersistenceTest {
    @Configuration @EntityScan(basePackageClasses = {User.class, QuestionBank.class})
    @EnableJpaRepositories(basePackageClasses = {UserRepository.class, QuestionBankRepository.class})
    @Import({SavedQuestionService.class, QuestionBankService.class}) static class Config {}
    @Autowired SavedQuestionService service;
    @Autowired SavedQuestionRepository saved;
    @Autowired QuestionBankRepository questions;
    @Autowired UserRepository users;
    @MockBean AdminAuditService audit;
    User owner, other;
    QuestionBank question;
    @BeforeEach void setup() {
        saved.deleteAll(); questions.deleteAll(); users.deleteAll();
        owner = users.save(User.builder().email("owner@example.test").username("owner").build());
        other = users.save(User.builder().email("other@example.test").username("other").build());
        question = questions.save(QuestionBank.builder().category("Backend").level("Junior").question("Transaction?").answer("A transaction.").build());
    }
    private SaveRequest request(String notes, StudyStatus status, Long version) { return new SaveRequest(notes, status, version); }

    @Test void savingIsIdempotentAndPreservesNotesOnReplay() {
        var first = service.save(owner.getId(), question.getId(), request("my notes", StudyStatus.REVIEWING, null));
        var replay = service.save(owner.getId(), question.getId(), request(null, null, null));
        assertThat(saved.count()).isEqualTo(1);
        assertThat(replay.id()).isEqualTo(first.id());
        assertThat(replay.notes()).isEqualTo("my notes");
        assertThat(replay.studyStatus()).isEqualTo(StudyStatus.REVIEWING);
    }

    @Test void privateNotesCanBeUpdatedAndClearedWithVersionProtection() {
        var first = service.save(owner.getId(), question.getId(), request("first", null, null));
        var updated = service.save(owner.getId(), question.getId(), request("", StudyStatus.MASTERED, first.version()));
        assertThat(updated.notes()).isEmpty();
        assertThat(updated.studyStatus()).isEqualTo(StudyStatus.MASTERED);
        assertThatThrownBy(() -> service.save(owner.getId(), question.getId(), request("stale", null, first.version())))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.STALE_CONTENT));
        assertThat(service.get(owner.getId(), question.getId()).notes()).isEmpty();
    }

    @Test void anotherAccountCannotReadDeleteOrModifyAnOwnersRecord() {
        service.save(owner.getId(), question.getId(), request("private", null, null));
        assertThatThrownBy(() -> service.get(other.getId(), question.getId())).isInstanceOf(AppException.class);
        service.delete(other.getId(), question.getId());
        assertThat(service.get(owner.getId(), question.getId()).notes()).isEqualTo("private");
        service.save(other.getId(), question.getId(), request("other account", null, null));
        assertThat(service.get(owner.getId(), question.getId()).notes()).isEqualTo("private");
        assertThat(service.summary(owner.getId()).total()).isEqualTo(1);
        assertThat(saved.count()).isEqualTo(2);
    }

    @Test void listSearchesNotesAndFiltersStatusWithinTheCurrentAccount() {
        service.save(owner.getId(), question.getId(), request("remember cache", StudyStatus.REVIEWING, null));
        service.save(other.getId(), question.getId(), request("remember cache", StudyStatus.MASTERED, null));
        assertThat(service.list(owner.getId(), "Backend", "Junior", "CACHE", StudyStatus.REVIEWING, 0, 12).getTotalElements()).isEqualTo(1);
        assertThat(service.list(owner.getId(), null, null, "CACHE", StudyStatus.MASTERED, 0, 12).getTotalElements()).isZero();
        assertThat(service.savedIds(other.getId(), java.util.List.of(question.getId()))).containsExactly(question.getId());
        assertThat(service.summary(owner.getId()).reviewing()).isEqualTo(1);
        assertThat(service.summary(owner.getId()).mastered()).isZero();
    }

    @Test void unpublishingHidesPrivateCopiesAndArchivedQuestionsRemainReadable() {
        service.save(owner.getId(), question.getId(), request("keep", null, null));
        question.setStatus(ContentStatus.ARCHIVED); question = questions.save(question);
        assertThat(service.get(owner.getId(), question.getId()).notes()).isEqualTo("keep");
        assertThatThrownBy(() -> service.save(other.getId(), question.getId(), request(null, null, null))).isInstanceOf(AppException.class);
        question.setStatus(ContentStatus.DRAFT); question = questions.save(question);
        assertThat(service.list(owner.getId(), null, null, null, null, 0, 12)).isEmpty();
        assertThat(service.summary(owner.getId()).total()).isZero();
        assertThatThrownBy(() -> service.get(owner.getId(), question.getId())).isInstanceOf(AppException.class);
        service.delete(owner.getId(), question.getId()); assertThat(saved.count()).isZero();
    }

    @Test void concurrentSavesCreateOnlyOneRecord() throws Exception {
        var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        Long userId = owner.getId(); var questionId = question.getId();
        try {
            var first = pool.submit(() -> { start.await(); return service.save(userId, questionId, request(null, null, null)); });
            var second = pool.submit(() -> { start.await(); return service.save(userId, questionId, request(null, null, null)); });
            start.countDown(); assertThat(first.get(10, TimeUnit.SECONDS).id()).isEqualTo(second.get(10, TimeUnit.SECONDS).id());
        } finally { pool.shutdownNow(); }
        assertThat(saved.count()).isEqualTo(1);
    }

    @Test void deleteIsIdempotentAndPaginationIsValidated() {
        service.save(owner.getId(), question.getId(), request(null, null, null));
        service.delete(owner.getId(), question.getId()); service.delete(owner.getId(), question.getId());
        assertThat(saved.count()).isZero();
        assertThatThrownBy(() -> service.list(owner.getId(), null, null, null, null, -1, 12)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.list(owner.getId(), null, null, null, null, 0, 101)).isInstanceOf(AppException.class);
    }
}
