package com.skillbuilder.catalog;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The checks made at startup. Matching is tested through the API. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RoleStackMatcherTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void refusesARoleThatHasNoMapping() {
        jdbc.sql("insert into roles (id, name) values ('astronaut', 'Astronaut')").update();

        assertRefused("Role 'astronaut' is in the database but has no skill mapping");
    }

    @Test
    void refusesAStackThatHasNoMapping() {
        jdbc.sql("insert into stacks (id, name) values ('rocket', 'Rocket')").update();

        assertRefused("Stack 'rocket' is in the database but has no skill mapping");
    }

    @Test
    void refusesAMappingWithoutARoleInTheDatabase() {
        jdbc.sql("delete from roles where id = 'ai-engineer'").update();

        assertRefused("Role 'ai-engineer' has a skill mapping but is not in the database");
    }

    @Test
    void refusesAMappedSkillThatIsNotInTheCatalog() {
        // Redis, which only the back-end developer needs
        jdbc.sql("delete from skills where id = 19").update();

        assertRefused("Role 'backend-developer' maps unknown skill id 19");
    }

    // The mapping is code, so the next two cases cannot be set up through the database

    @Test
    void refusesAMappingWithNoSkills() {
        assertThatThrownBy(() -> RoleStackMatcher.check("Stack", Set.of("mern"), Map.of("mern", List.of()), id -> true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Stack 'mern' has no skills in its mapping");
    }

    @Test
    void refusesAMappingThatRepeatsASkill() {
        assertThatThrownBy(() -> RoleStackMatcher.check(
                "Stack", Set.of("mern"), Map.of("mern", List.of(12, 49, 12)), id -> true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Stack 'mern' maps skill id 12 twice");
    }

    private void assertRefused(String message) {
        assertThatThrownBy(() -> new RoleStackMatcher(jdbc, new SkillCatalog(jdbc)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(message);
    }
}
