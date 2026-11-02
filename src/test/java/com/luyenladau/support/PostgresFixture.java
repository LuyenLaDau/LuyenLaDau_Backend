package com.luyenladau.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import java.sql.*;

/** Only used with the explicitly supplied disposable PostgreSQL fixture. */
public final class PostgresFixture {
    private static boolean initialized;
    public static String url() { return System.getProperty("admin.pg.url"); }
    public static String rootPassword() { return System.getProperty("admin.pg.password"); }
    public static String runtimePassword() { return rootPassword() + "-runtime"; }
    public static String migrationPassword() { return rootPassword() + "-migration"; }
    public static Connection root() throws SQLException { return DriverManager.getConnection(url(), "review", rootPassword()); }
    public static synchronized void configure(DynamicPropertyRegistry registry) {
        if (!initialized) {
            try (var connection = root(); var sql = connection.createStatement()) {
                try (var marker = sql.executeQuery("select current_setting('lld.disposable', true)")) {
                    if (!marker.next() || !"admin-review".equals(marker.getString(1))) throw new IllegalStateException("Refusing to test against a database without the disposable fixture marker");
                }
                if (!rootPassword().matches("[A-Za-z0-9_-]{24,}")) throw new IllegalStateException("Invalid disposable fixture credential format");
                sql.execute("create role lld_migrator login password '" + migrationPassword() + "'");
                sql.execute("create role lld_runtime login password '" + runtimePassword() + "'");
                sql.execute("alter schema public owner to lld_migrator");
                sql.execute("grant usage on schema public to lld_runtime");
                sql.execute("alter default privileges for role lld_migrator in schema public grant select,insert,update,delete on tables to lld_runtime");
                sql.execute("alter default privileges for role lld_migrator in schema public grant usage,select on sequences to lld_runtime");
                sql.execute("create extension if not exists vector");
                initialized = true;
            } catch (SQLException failure) { throw new IllegalStateException("Cannot prepare the disposable PostgreSQL roles", failure); }
        }
        registry.add("spring.datasource.url", PostgresFixture::url);
        registry.add("spring.datasource.username", () -> "lld_runtime");
        registry.add("spring.datasource.password", PostgresFixture::runtimePassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/production");
        registry.add("spring.flyway.url", PostgresFixture::url);
        registry.add("spring.flyway.user", () -> "lld_migrator");
        registry.add("spring.flyway.password", PostgresFixture::migrationPassword);
    }
}
