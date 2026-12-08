package com.skillbuilder.profile;

import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** Migrates a database that already has a profile skill. Runs without the application. */
@Testcontainers
class UserSkillSourceMigrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void givesEveryExistingSkillTheProfileSource() {
        DriverManagerDataSource database = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        // The schema as it was before skills had a source
        Flyway.configure().dataSource(database).target("5").load().migrate();
        JdbcClient jdbc = JdbcClient.create(database);
        UUID account = UUID.randomUUID();
        jdbc.sql("insert into accounts (id, email) values (?, ?)").params(account, account + "@example.com").update();
        jdbc.sql("insert into user_skills (account_id, skill_id, level, years) values (?, 14, 'EXPERT', 9)")
                .param(account)
                .update();

        Flyway.configure().dataSource(database).load().migrate();

        assertThat(jdbc.sql("select source from user_skills").query(String.class).list())
                .containsExactly("PROFILE");
    }
}
