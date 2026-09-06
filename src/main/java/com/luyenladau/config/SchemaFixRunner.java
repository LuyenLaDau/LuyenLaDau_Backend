package com.luyenladau.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * One-time schema migration: ensure the password column in users table
 * is nullable to support Google OAuth users (who don't have a password).
 *
 * Hibernate ddl-auto=update cannot drop NOT NULL constraints, so we
 * run this ALTER manually at startup. It is idempotent — running it
 * on an already-nullable column is a no-op.
 */
@Slf4j
@Component
public class SchemaFixRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public SchemaFixRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("ALTER TABLE users ALTER COLUMN password DROP NOT NULL");
            log.info("Schema fix applied: users.password is now nullable (Google OAuth support)");
        } catch (Exception e) {
            // Column might already be nullable — that's fine
            log.debug("Schema fix skipped (password column may already be nullable): {}", e.getMessage());
        }
    }
}
