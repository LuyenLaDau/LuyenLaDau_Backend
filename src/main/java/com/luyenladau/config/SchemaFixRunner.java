package com.luyenladau.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Development schema upgrades for nullable passwords/legacy owners and
 * case-insensitive username uniqueness and supported authentication providers.
 * Production uses Flyway migrations.
 *
 * Hibernate ddl-auto=update cannot drop NOT NULL constraints, so we
 * run this ALTER manually at startup. It is idempotent — running it
 * on an already-nullable column is a no-op.
 */
@Slf4j
@Component
@org.springframework.context.annotation.Profile("!prod & !production")
public class SchemaFixRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public SchemaFixRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute("ALTER TABLE users ALTER COLUMN password DROP NOT NULL");
        jdbcTemplate.execute("ALTER TABLE interview_sessions ALTER COLUMN user_id DROP NOT NULL");
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_ci ON users (lower(username))");
        // Hibernate schema update does not widen CHECK constraints when an enum grows.
        // Replace and validate inside one transaction, keeping existing accounts intact.
        jdbcTemplate.execute("ALTER TABLE users DROP CONSTRAINT IF EXISTS users_auth_provider_check");
        jdbcTemplate.execute("ALTER TABLE users ADD CONSTRAINT users_auth_provider_check CHECK (auth_provider IN ('LOCAL', 'GOOGLE', 'BOTH')) NOT VALID");
        jdbcTemplate.execute("ALTER TABLE users VALIDATE CONSTRAINT users_auth_provider_check");
        log.info("Development account and interview schema constraints applied");
    }
}
