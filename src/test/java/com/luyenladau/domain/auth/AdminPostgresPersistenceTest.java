package com.luyenladau.domain.auth;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.test.context.*;
import com.luyenladau.support.PostgresFixture;

/** Repeats the suspension, JWT, audit and concurrent cross-demotion checks on real PostgreSQL. */
@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
class AdminPostgresPersistenceTest extends AdminAccountPersistenceTest {
    @DynamicPropertySource static void postgres(DynamicPropertyRegistry registry) { PostgresFixture.configure(registry); }
}
