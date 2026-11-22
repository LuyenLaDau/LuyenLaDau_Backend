package com.luyenladau.domain.admin;

import com.luyenladau.support.PostgresFixture;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.*;
import org.springframework.transaction.annotation.*;
import java.sql.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
@DataJpaTest(properties = {"spring.jpa.show-sql=false", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = ProductionMigrationTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ProductionMigrationTest {
    @Configuration @EntityScan("com.luyenladau.domain") @EnableJpaRepositories("com.luyenladau.domain") static class Config {}
    @DynamicPropertySource static void postgres(DynamicPropertyRegistry registry) { PostgresFixture.configure(registry); }

    @Test void runtimeCanReadMigratedTablesButCannotAlterTheSchemaOrCreateTables() throws Exception {
        try (var connection = DriverManager.getConnection(PostgresFixture.url(), "lld_runtime", PostgresFixture.runtimePassword()); var sql = connection.createStatement()) {
            assertDoesNotThrow(() -> sql.executeQuery("select id from admin_audit_events limit 1"));
            assertDoesNotThrow(() -> sql.executeQuery("select id from document_embeddings limit 1"));
            assertThrows(SQLException.class, () -> sql.execute("create table should_not_be_allowed(id bigint)"));
            assertThrows(SQLException.class, () -> sql.execute("alter table users add column should_not_be_allowed integer"));
        }
    }
    @Test void legacyBaselineUpgradePreservesCvBytesOwnershipAndExistingContent() throws Exception {
        String schema = "legacy_fixture";
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            sql.execute("create schema " + schema + " authorization lld_migrator");
        }
        Flyway.configure().dataSource(PostgresFixture.url(), "lld_migrator", PostgresFixture.migrationPassword()).schemas(schema)
                .locations("classpath:db/production").target(MigrationVersion.fromVersion("1")).load().migrate();
        UUID cv = UUID.randomUUID(); byte[] bytes = new byte[]{7, 1, 9, 3};
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            connection.setSchema(schema);
            sql.execute("drop table admin_audit_events");
            sql.execute("alter table users drop column enabled, drop column disabled_reason, drop column disabled_at, drop column last_login_at");
            sql.execute("alter table problems drop column status, drop column version");
            sql.execute("alter table question_bank drop column status, drop column version, drop column fingerprint");
            sql.execute("alter table account_email_jobs drop column last_failure");
            sql.execute("alter table users drop constraint users_auth_provider_check");
            sql.execute("alter table users add constraint users_auth_provider_check check (auth_provider in ('LOCAL','GOOGLE'))");
            sql.execute("alter table submissions drop constraint submissions_language_check");
            sql.execute("alter table submissions add constraint submissions_language_check check (language in ('PYTHON','JAVA','CPP','GO'))");
            sql.execute("insert into users(id,email,username,role,auth_provider,session_version,email_verified,registration_pending) values(99,'legacy@example.test','legacy','USER','LOCAL',0,true,false)");
            try (var statement = connection.prepareStatement("insert into cv_evaluations(id,owner_user_id,file_name,file_content,created_at) values(?,99,'original.pdf',?,now())")) { statement.setObject(1, cv); statement.setBytes(2, bytes); statement.executeUpdate(); }
            sql.execute("insert into problems(code,title,category,description,difficulty) values('LEGACY','Old title','Array','Original description','EASY')");
            // Simulate an explicit operator baseline of an existing, unversioned database.
            sql.execute("drop table flyway_schema_history");
        }
        var migrate = Flyway.configure().dataSource(PostgresFixture.url(), "lld_migrator", PostgresFixture.migrationPassword()).schemas(schema)
                .locations("classpath:db/production").baselineVersion("1").load();
        migrate.baseline(); migrate.migrate();
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            connection.setSchema(schema);
            try (var rows = sql.executeQuery("select enabled from users where id=99")) { assertTrue(rows.next()); assertTrue(rows.getBoolean(1)); }
            try (var rows = sql.executeQuery("select owner_user_id,file_content from cv_evaluations where id='" + cv + "'")) { assertTrue(rows.next()); assertEquals(99, rows.getLong(1)); assertArrayEquals(bytes, rows.getBytes(2)); }
            try (var rows = sql.executeQuery("select status,description from problems where code='LEGACY'")) { assertTrue(rows.next()); assertEquals("PUBLISHED", rows.getString(1)); assertEquals("Original description", rows.getString(2)); }
            assertDoesNotThrow(() -> sql.execute("insert into submissions(id,user_id,language,code,status) values('legacy-javascript',99,'JAVASCRIPT','console.log(1)','SUCCESS')"));
            try (var rows = sql.executeQuery("select language from submissions where id='legacy-javascript'")) { assertTrue(rows.next()); assertEquals("JAVASCRIPT", rows.getString(1)); }
            assertDoesNotThrow(() -> sql.execute("update users set auth_provider='BOTH' where id=99"));
            try (var rows = sql.executeQuery("select auth_provider from users where id=99")) { assertTrue(rows.next()); assertEquals("BOTH", rows.getString(1)); }
            assertThrows(SQLException.class, () -> sql.execute("update users set auth_provider='UNKNOWN' where id=99"));
        }
    }
}
