package com.skillbuilder.catalog;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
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
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The seeded skills table and what the database refuses. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SkillsTableTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void holdsExactlyTheEntriesOfSkillsJson() {
        List<Map<String, Object>> file = JsonMapper.shared()
                .readValue(Path.of("skills.json").toFile(), new TypeReference<>() {
                });

        List<Map<String, Object>> rows = jdbc.sql("select id, name, parent_id from skills").query().listOfRows();

        assertThat(rows).hasSize(100).containsExactlyInAnyOrderElementsOf(file);
    }

    @Test
    void refusesAnIdThatIsTaken() {
        assertThatThrownBy(() -> insert(7, "Something new", null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refusesANameThatDiffersOnlyInCase() {
        assertThatThrownBy(() -> insert(9001, "jAVA", null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refusesABlankName() {
        assertThatThrownBy(() -> insert(9001, "  ", null)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesAParentThatIsNotASkill() {
        assertThatThrownBy(() -> insert(9001, "Something new", 9002))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesToRemoveASkillThatIsReferenced() {
        // Node.js is the parent of Next.js
        assertThatThrownBy(() -> jdbc.sql("delete from skills where id = 33").update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insert(int id, String name, Integer parentId) {
        jdbc.sql("insert into skills (id, name, parent_id) values (?, ?, ?)").params(id, name, parentId).update();
    }
}
