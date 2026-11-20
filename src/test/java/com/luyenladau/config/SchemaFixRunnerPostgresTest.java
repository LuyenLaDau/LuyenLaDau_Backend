package com.luyenladau.config;

import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.SQLException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
class SchemaFixRunnerPostgresTest {
    @Test void developmentUpgradeAllowsGoogleAndPasswordAndIsSafeToRepeat() throws Exception {
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            try (var marker = sql.executeQuery("select current_setting('lld.disposable', true)")) {
                assertTrue(marker.next()); assertEquals("admin-review", marker.getString(1));
            }
            String schema = "startup_fixture_" + UUID.randomUUID().toString().replace("-", "");
            sql.execute("create schema " + schema); connection.setSchema(schema);
            sql.execute("create table users (id bigint primary key, username varchar(50), password varchar(255) not null, auth_provider varchar(255) not null constraint users_auth_provider_check check (auth_provider in ('LOCAL','GOOGLE')), role varchar(20) not null default 'USER')");
            sql.execute("create table interview_sessions (id uuid primary key, user_id uuid not null)");
            sql.execute("create table problems(code varchar(10), status varchar(20))");
            sql.execute("insert into problems values('BT000010','DRAFT')");
            sql.execute("insert into users(id,username,password,auth_provider) values (1,'google_owner','legacy-placeholder','GOOGLE')");
            assertThrows(SQLException.class, () -> sql.execute("update users set auth_provider='BOTH' where id=1"));
            var dataSource = new SingleConnectionDataSource(connection, true);
            var template = new JdbcTemplate(dataSource);
            var transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
            var runner = new SchemaFixRunner(template);
            for (int attempt = 0; attempt < 2; attempt++) {
                transactions.executeWithoutResult(status -> runner.run(new DefaultApplicationArguments()));
                try (var rows = sql.executeQuery("select nextval('problem_code_seq')")) {
                    assertTrue(rows.next()); assertEquals(11 + attempt, rows.getLong(1));
                }
            }
            assertDoesNotThrow(() -> sql.execute("update users set auth_provider='BOTH',password=null where id=1"));
            try (var rows = sql.executeQuery("select username,auth_provider,password from users where id=1")) {
                assertTrue(rows.next()); assertEquals("google_owner", rows.getString(1));
                assertEquals("BOTH", rows.getString(2)); assertNull(rows.getString(3));
            }
            assertThrows(SQLException.class, () -> sql.execute("update users set auth_provider='UNKNOWN' where id=1"));
            sql.execute("update users set role='ADMIN' where id=1");
            assertThrows(SQLException.class, () -> sql.execute("insert into users(id,username,auth_provider,role) values (2,'second_admin','LOCAL','ADMIN')"));
        }
    }
}
