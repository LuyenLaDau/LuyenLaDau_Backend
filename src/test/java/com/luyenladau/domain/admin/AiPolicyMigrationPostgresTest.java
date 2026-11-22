package com.luyenladau.domain.admin;

import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ClassPathResource;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="admin.pg.url", matches=".+")
class AiPolicyMigrationPostgresTest {
    @Test void defaultAllowsExistingAccountsAndSettingsSurviveMigrationRerunAndNewConnection() throws Exception {
        String schema="ai_policy_"+UUID.randomUUID().toString().replace("-", "");
        var migration=new ClassPathResource("db/production/V9__ai_access_controls.sql").getContentAsString(StandardCharsets.UTF_8);
        try(var connection=PostgresFixture.root(); var sql=connection.createStatement()) {
            sql.execute("create schema "+schema); connection.setSchema(schema);
            sql.execute("create table users(id bigint primary key, enabled boolean not null default true)");
            sql.execute("insert into users(id) values(1),(2)"); sql.execute(migration);
            try(var rows=sql.executeQuery("select count(*) from users where ai_enabled")){assertTrue(rows.next());assertEquals(2,rows.getLong(1));}
            sql.execute("update users set ai_enabled=false where id=1");
            sql.execute("update ai_policy_settings set enabled=false where id=1");sql.execute(migration);
        }
        try(var connection=PostgresFixture.root(); var sql=connection.createStatement()) {
            connection.setSchema(schema);
            try(var rows=sql.executeQuery("select enabled from ai_policy_settings where id=1")){assertTrue(rows.next());assertFalse(rows.getBoolean(1));}
            try(var rows=sql.executeQuery("select enabled,ai_enabled from users where id=1")){assertTrue(rows.next());assertTrue(rows.getBoolean(1));assertFalse(rows.getBoolean(2));}
            assertThrows(java.sql.SQLException.class,()->sql.execute("insert into ai_policy_settings(id,enabled) values(2,true)"));
        }
    }
}
