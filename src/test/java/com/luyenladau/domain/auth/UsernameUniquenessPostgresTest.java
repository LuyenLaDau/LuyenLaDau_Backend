package com.luyenladau.domain.auth;

import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.*;
import org.springframework.transaction.annotation.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the real functional unique index, including simultaneous writes. */
@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
@DataJpaTest(properties = {"spring.jpa.show-sql=false", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = UsernameUniquenessPostgresTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class UsernameUniquenessPostgresTest {
    @Configuration @EntityScan("com.luyenladau.domain") @EnableJpaRepositories("com.luyenladau.domain") static class Config {}
    @DynamicPropertySource static void postgres(DynamicPropertyRegistry registry) { PostgresFixture.configure(registry); }
    @Autowired UserRepository users;

    @AfterEach void cleanup() {
        users.findByEmail("username-first@example.test").ifPresent(users::delete);
        users.findByEmail("username-second@example.test").ifPresent(users::delete);
    }

    @Test void databaseRejectsCaseInsensitiveDuplicatesOnInsertAndUpdate() {
        var first = users.saveAndFlush(User.builder().username("UsernameFixture").email("username-first@example.test").build());
        assertThrows(DataIntegrityViolationException.class,
                () -> users.saveAndFlush(User.builder().username("USERNAMEFIXTURE").email("username-second@example.test").build()));
        var second = users.saveAndFlush(User.builder().username("OtherFixture").email("username-second@example.test").build());
        second.setUsername("usernamefixture");
        assertThrows(DataIntegrityViolationException.class, () -> users.saveAndFlush(second));
        assertEquals("UsernameFixture", users.findById(first.getId()).orElseThrow().getUsername());
        assertEquals("OtherFixture", users.findById(second.getId()).orElseThrow().getUsername());
    }

    @Test void simultaneousCreationsCannotClaimTheSameUsernameWithDifferentCase() throws Exception {
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> attemptCreate("ConcurrentFixture", "username-first@example.test", ready, start));
            var second = executor.submit(() -> attemptCreate("CONCURRENTFIXTURE", "username-second@example.test", ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            assertEquals(1, first.get(15, TimeUnit.SECONDS) + second.get(15, TimeUnit.SECONDS));
            assertEquals(1, users.findAllByUsernameIgnoreCase("concurrentfixture").size());
        } finally { start.countDown(); }
    }

    private int attemptCreate(String username, String email, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for concurrent creation");
        try { users.saveAndFlush(User.builder().username(username).email(email).build()); return 1; }
        catch (DataIntegrityViolationException expected) { return 0; }
    }
}
