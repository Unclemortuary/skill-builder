package com.skillbuilder.profile;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the user_skills table refuses, whatever the application does. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserSkillsTableTest {

    private static final int POSTGRESQL = 14;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void keepsOneRowPerAccountAndSkill() {
        UUID account = newAccount();
        insert(account, POSTGRESQL, "BASIC", 1);

        assertThatThrownBy(() -> insert(account, POSTGRESQL, "EXPERT", 2)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refusesALevelOutsideTheFour() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insert(account, POSTGRESQL, "GURU", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 51})
    void refusesYearsOutOfRange(int years) {
        UUID account = newAccount();

        assertThatThrownBy(() -> insert(account, POSTGRESQL, "BASIC", years))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesASourceOutsideTheTwo() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insert(account, POSTGRESQL, "BASIC", 1, "IMPORT"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesASkillWithoutASource() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insert(account, POSTGRESQL, "BASIC", 1, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesASkillThatIsNotInTheCatalog() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insert(account, 999999, "BASIC", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletesTheSkillsTogetherWithTheirAccount() {
        UUID leaving = newAccount();
        UUID staying = newAccount();
        insert(leaving, POSTGRESQL, "BASIC", 1);
        insert(staying, POSTGRESQL, "BASIC", 1);

        jdbc.sql("delete from accounts where id = ?").param(leaving).update();

        assertThat(jdbc.sql("select account_id from user_skills").query(UUID.class).list())
                .containsExactly(staying);
    }

    private UUID newAccount() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into accounts (id, email) values (?, ?)").params(id, id + "@example.com").update();
        return id;
    }

    private void insert(UUID account, int skill, String level, int years) {
        insert(account, skill, level, years, "PROFILE");
    }

    private void insert(UUID account, int skill, String level, int years, String source) {
        jdbc.sql("insert into user_skills (account_id, skill_id, level, years, source) values (?, ?, ?, ?, ?)")
                .params(account, skill, level, years, source)
                .update();
    }
}
