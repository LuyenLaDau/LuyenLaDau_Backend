package com.luyenladau.config;

import com.luyenladau.domain.codeexecution.entity.Problem;
import com.luyenladau.domain.codeexecution.entity.TestCase;
import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.support.PostgresFixture;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.Connection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
class ContentSchemaUpdatePostgresTest {
    @ParameterizedTest
    @ValueSource(strings = {"status", "version"})
    void schemaUpdateRepairsLegacyColumnTypesAndCanRunAgainWithoutChangingContent(String column) throws Exception {
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            requireDisposable(connection);
            String schema = "content_update_" + UUID.randomUUID().toString().replace("-", "");
            sql.execute("create schema " + schema);
            connection.setSchema(schema);
            applySchema(schema, "create");
            sql.execute("insert into problems(code,title,difficulty,category,description,status) values ('LEGACY','Old problem','EASY','Array','Original description','DRAFT')");
            sql.execute("insert into question_bank(id,category,level,question,answer,status) values ('" + UUID.randomUUID() + "','Backend','Junior','Original question','Original answer','ARCHIVED')");
            for (String table : new String[]{"problems", "question_bank"}) {
                sql.execute("alter table " + table + " alter column " + column + " type "
                        + (column.equals("status") ? "varchar(255)" : "integer"));
            }
            for (int attempt = 0; attempt < 2; attempt++) {
                applySchema(schema, "update");
                for (String table : new String[]{"problems", "question_bank"}) assertColumnTypesAndDefaults(connection, schema, table);
            }
            try (var row = sql.executeQuery("select status,description,version from problems where code='LEGACY'")) {
                assertTrue(row.next()); assertEquals("DRAFT", row.getString(1));
                assertEquals("Original description", row.getString(2)); assertEquals(0, row.getLong(3));
            }
            try (var row = sql.executeQuery("select status,question,answer,version from question_bank")) {
                assertTrue(row.next()); assertEquals("ARCHIVED", row.getString(1));
                assertEquals("Original question", row.getString(2)); assertEquals("Original answer", row.getString(3));
                assertEquals(0, row.getLong(4));
            }
        }
    }

    @Test void newlyCreatedTablesUsePublishedAndZeroDefaultsForSqlInserts() throws Exception {
        try (var connection = PostgresFixture.root(); var sql = connection.createStatement()) {
            requireDisposable(connection);
            String schema = "content_create_" + UUID.randomUUID().toString().replace("-", "");
            sql.execute("create schema " + schema);
            connection.setSchema(schema);
            applySchema(schema, "create");
            sql.execute("insert into problems(code,title,difficulty,category,description) values ('NEW','New problem','EASY','Array','Description')");
            sql.execute("insert into question_bank(id,category,level,question,answer) values ('" + UUID.randomUUID() + "','Backend','Junior','Question','Answer')");
            for (String table : new String[]{"problems", "question_bank"}) {
                assertColumnTypesAndDefaults(connection, schema, table);
                try (var row = sql.executeQuery("select status,version from " + table)) {
                    assertTrue(row.next()); assertEquals("PUBLISHED", row.getString(1)); assertEquals(0, row.getLong(2));
                }
            }
        }
    }

    private void requireDisposable(Connection connection) throws Exception {
        try (var sql = connection.createStatement(); var row = sql.executeQuery("select current_setting('lld.disposable', true)")) {
            assertTrue(row.next()); assertEquals("admin-review", row.getString(1));
        }
    }

    private void applySchema(String schema, String action) {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.connection.url", PostgresFixture.url())
                .applySetting("hibernate.connection.username", "review")
                .applySetting("hibernate.connection.password", PostgresFixture.rootPassword())
                .applySetting("hibernate.default_schema", schema)
                .applySetting("hibernate.hbm2ddl.auto", action)
                .applySetting("hibernate.hbm2ddl.halt_on_error", true)
                .build();
        try {
            try (var factory = new MetadataSources(registry).addAnnotatedClass(Problem.class)
                    .addAnnotatedClass(TestCase.class).addAnnotatedClass(QuestionBank.class)
                    .buildMetadata().buildSessionFactory()) {
                assertTrue(factory.isOpen());
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    private void assertColumnTypesAndDefaults(Connection connection, String schema, String table) throws Exception {
        try (var query = connection.prepareStatement("select column_name,data_type,character_maximum_length,column_default,is_nullable from information_schema.columns where table_schema=? and table_name=? and column_name in ('status','version') order by column_name")) {
            query.setString(1, schema); query.setString(2, table);
            try (var row = query.executeQuery()) {
                assertTrue(row.next()); assertEquals("status", row.getString(1));
                assertEquals("character varying", row.getString(2)); assertEquals(20, row.getInt(3));
                assertTrue(row.getString(4).contains("'PUBLISHED'")); assertEquals("NO", row.getString(5));
                assertTrue(row.next()); assertEquals("version", row.getString(1));
                assertEquals("bigint", row.getString(2)); assertEquals("0", row.getString(4)); assertEquals("NO", row.getString(5));
                assertFalse(row.next());
            }
        }
    }
}
