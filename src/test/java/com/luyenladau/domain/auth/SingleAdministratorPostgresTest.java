package com.luyenladau.domain.auth;

import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ClassPathResource;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
class SingleAdministratorPostgresTest {
    private final String schema = "single_admin_" + UUID.randomUUID().toString().replace("-", "");

    private Connection prepare() throws Exception {
        var connection = PostgresFixture.root();
        try (var sql = connection.createStatement()) {
            try (var marker = sql.executeQuery("select current_setting('lld.disposable', true)")) {
                assertTrue(marker.next()); assertEquals("admin-review", marker.getString(1));
            }
            sql.execute("create schema " + schema); connection.setSchema(schema);
            sql.execute("create table users(id bigint primary key, role varchar(20) not null, enabled boolean not null default true)");
        }
        return connection;
    }
    private void migrate(Connection connection) throws Exception {
        try (var sql = connection.createStatement()) {
            sql.execute(new ClassPathResource("db/production/V8__single_administrator.sql").getContentAsString(StandardCharsets.UTF_8));
        }
    }

    @Test void existingAdministratorIsPreservedAndSecondInsertOrPromotionIsRejected() throws Exception {
        try (var connection = prepare(); var sql = connection.createStatement()) {
            sql.execute("insert into users(id,role) values (1,'ADMIN'),(2,'USER'),(3,'USER')");
            migrate(connection); migrate(connection);
            assertThrows(SQLException.class, () -> sql.execute("insert into users(id,role) values (4,'ADMIN')"));
            assertThrows(SQLException.class, () -> sql.execute("update users set role='ADMIN' where id=2"));
            try (var result = sql.executeQuery("select id from users where role='ADMIN'")) {
                assertTrue(result.next()); assertEquals(1, result.getLong(1)); assertFalse(result.next());
            }
            try (var result = sql.executeQuery("select count(*) from users")) { assertTrue(result.next()); assertEquals(3, result.getInt(1)); }
        }
    }

    @Test void disabledAdministratorStillOccupiesTheSingleSlot() throws Exception {
        try (var connection = prepare(); var sql = connection.createStatement()) {
            sql.execute("insert into users(id,role,enabled) values (1,'ADMIN',false)"); migrate(connection);
            assertThrows(SQLException.class, () -> sql.execute("insert into users(id,role) values (2,'ADMIN')"));
        }
    }

    @Test void legacyMultipleAdministratorsAreRejectedWithoutDemotingOrDeletingAnyone() throws Exception {
        try (var connection = prepare(); var sql = connection.createStatement()) {
            sql.execute("insert into users(id,role) values (1,'ADMIN'),(2,'ADMIN')");
            assertThrows(SQLException.class, () -> migrate(connection));
            try (var result = sql.executeQuery("select count(*) from users where role='ADMIN'")) {
                assertTrue(result.next()); assertEquals(2, result.getInt(1));
            }
        }
    }

    @Test void concurrentFirstAdministratorCreationsCannotProduceTwoAdministrators() throws Exception {
        try (var connection = prepare()) { migrate(connection); }
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> create(1, ready, start));
            var second = executor.submit(() -> create(2, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            assertEquals(1, first.get(15, TimeUnit.SECONDS) + second.get(15, TimeUnit.SECONDS));
        } finally { start.countDown(); }
    }
    private int create(int id, CountDownLatch ready, CountDownLatch start) throws Exception {
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            connection.setSchema(schema); ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent test did not start");
            try { sql.execute("insert into users(id,role) values (" + id + ",'ADMIN')"); return 1; }
            catch (SQLException denied) { assertEquals("23505", denied.getSQLState()); return 0; }
        }
    }
}
