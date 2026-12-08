package com.skillbuilder.goal;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.SkillCatalog;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static com.skillbuilder.goal.TestAccounts.newAccount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The rules of goals hold for any caller of the service. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({GoalService.class, SkillCatalog.class, RoleStackMatcher.class})
class GoalServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private GoalService goals;

    @Autowired
    private JdbcClient jdbc;

    @ParameterizedTest
    @MethodSource("draftsBreakingARule")
    void createsNoGoalThatBreaksARule(GoalService.Draft draft) {
        UUID account = newAccount(jdbc);

        assertThatThrownBy(() -> goals.create(account, draft))
                .isInstanceOf(GoalService.InvalidGoalException.class)
                .hasMessageStartingWith("The goal breaks the rules");

        assertThat(goals.find(account)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("draftsBreakingARule")
    void keepsTheSavedGoalWhenItsReplacementBreaksARule(GoalService.Draft draft) {
        UUID account = newAccount(jdbc);
        var saved = goals.create(account, draft(Set.of(), Set.of(), Set.of(56)));

        assertThatThrownBy(() -> goals.replace(account, draft)).isInstanceOf(GoalService.InvalidGoalException.class);

        assertThat(goals.find(account)).isEqualTo(saved);
    }

    static Stream<GoalService.Draft> draftsBreakingARule() {
        return Stream.of(
                // No skill
                draft(Set.of(), Set.of(), Set.of()),
                // Node.js without JavaScript
                draft(Set.of(), Set.of(), Set.of(33)),
                // A role, then a stack, with none of its skills
                draft(Set.of("java-developer"), Set.of(), Set.of(7)),
                draft(Set.of(), Set.of("t3"), Set.of(7)));
    }

    private static GoalService.Draft draft(Set<String> roleIds, Set<String> stackIds, Set<Integer> skillIds) {
        return new GoalService.Draft(null, roleIds, stackIds, skillIds);
    }
}
