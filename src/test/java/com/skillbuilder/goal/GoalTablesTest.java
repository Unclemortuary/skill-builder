package com.skillbuilder.goal;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

import static com.skillbuilder.goal.TestAccounts.newAccount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the goal tables refuse and delete, whatever the application does. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class GoalTablesTest {

    private static final List<String> TABLES = List.of("goals", "goal_roles", "goal_stacks", "goal_skills");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void keepsOneGoalPerAccount() {
        UUID account = newAccountWithGoal();

        assertThatThrownBy(() -> insertGoal(account, null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refusesASummaryOver2000Characters() {
        UUID account = newAccount(jdbc);

        assertThatThrownBy(() -> insertGoal(account, "a".repeat(2001)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "insert into goal_roles (account_id, role_id) values (?, 'astronaut')",
            "insert into goal_stacks (account_id, stack_id) values (?, 'nope')",
            "insert into goal_skills (account_id, skill_id) values (?, 999999)"})
    void refusesAnIdThatIsNotInTheCatalog(String insert) {
        UUID account = newAccountWithGoal();

        assertThatThrownBy(() -> jdbc.sql(insert).param(account).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @CsvSource({"accounts, id", "goals, account_id"})
    void deletesEveryPartOfAGoalWithItsAccountOrItsGoalRow(String table, String column) {
        UUID leaving = newAccountWithGoal();
        UUID staying = newAccountWithGoal();

        jdbc.sql("delete from " + table + " where " + column + " = ?").param(leaving).update();

        for (String goalTable : TABLES) {
            assertThat(jdbc.sql("select account_id from " + goalTable).query(UUID.class).list())
                    .as(goalTable)
                    .containsExactly(staying);
        }
    }

    /** With one role, one stack and one skill. */
    private UUID newAccountWithGoal() {
        UUID account = newAccount(jdbc);
        insertGoal(account, "Learn Java");
        jdbc.sql("insert into goal_roles (account_id, role_id) values (?, 'java-developer')").param(account).update();
        jdbc.sql("insert into goal_stacks (account_id, stack_id) values (?, 't3')").param(account).update();
        jdbc.sql("insert into goal_skills (account_id, skill_id) values (?, 56)").param(account).update();
        return account;
    }

    private void insertGoal(UUID account, String summary) {
        jdbc.sql("insert into goals (account_id, summary) values (?, ?)").params(account, summary).update();
    }
}
