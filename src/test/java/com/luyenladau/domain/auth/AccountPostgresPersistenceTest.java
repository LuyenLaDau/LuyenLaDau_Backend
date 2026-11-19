package com.luyenladau.domain.auth;

import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Repeat password reset, Google linking and session tests on the migrated schema. */
@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
class AccountPostgresPersistenceTest extends AccountPersistenceTest {
    @DynamicPropertySource static void postgres(DynamicPropertyRegistry registry) { PostgresFixture.configure(registry); }
    @Autowired UserRepository postgresUsers;

    @Override @Test
    void legacyAmbiguousUsernamesAreRejectedInsteadOfChoosingAnArbitraryOwner() {
        // PostgreSQL's migrated index prevents the legacy ambiguity at write time.
        assertThrows(DataIntegrityViolationException.class,
                () -> postgresUsers.saveAndFlush(User.builder().username("OWNER").email("other@example.test").build()));
    }
}
