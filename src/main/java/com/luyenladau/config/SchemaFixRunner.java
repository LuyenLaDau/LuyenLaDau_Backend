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
@org.springframework.core.annotation.Order(0)
@org.springframework.context.annotation.Profile("!prod & !production")
public class SchemaFixRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public SchemaFixRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void run(ApplicationArguments args) {
        if (Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT to_regclass('problems') IS NOT NULL", Boolean.class))) {
            try {
                jdbcTemplate.execute(new org.springframework.core.io.ClassPathResource("db/production/V10__problem_catalog_management.sql")
                        .getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException("Cannot load the problem catalog migration", failure);
            }
        }
        jdbcTemplate.execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS ai_enabled boolean NOT NULL DEFAULT true");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS ai_policy_settings (id integer PRIMARY KEY CHECK (id = 1), enabled boolean NOT NULL DEFAULT true)");
        jdbcTemplate.execute("INSERT INTO ai_policy_settings (id, enabled) VALUES (1, true) ON CONFLICT (id) DO NOTHING");
        jdbcTemplate.execute("ALTER TABLE users ALTER COLUMN password DROP NOT NULL");
        jdbcTemplate.execute("ALTER TABLE interview_sessions ALTER COLUMN user_id DROP NOT NULL");
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_ci ON users (lower(username))");
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uq_users_single_admin ON users (role) WHERE role = 'ADMIN'");
        // Hibernate schema update does not widen CHECK constraints when an enum grows.
        // Replace and validate inside one transaction, keeping existing accounts intact.
        jdbcTemplate.execute("ALTER TABLE users DROP CONSTRAINT IF EXISTS users_auth_provider_check");
        jdbcTemplate.execute("ALTER TABLE users ADD CONSTRAINT users_auth_provider_check CHECK (auth_provider IN ('LOCAL', 'GOOGLE', 'BOTH')) NOT VALID");
        jdbcTemplate.execute("ALTER TABLE users VALIDATE CONSTRAINT users_auth_provider_check");
        log.info("Development account and interview schema constraints applied");
    }
}
