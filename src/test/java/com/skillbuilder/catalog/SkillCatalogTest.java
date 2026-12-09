package com.skillbuilder.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The lookups that other features use. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(SkillCatalog.class)
class SkillCatalogTest {

    private static final int JAVASCRIPT = 7;
    private static final int NODE_JS = 33;
    private static final int NEXT_JS = 113;
    private static final int UNKNOWN = 9999;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private SkillCatalog catalog;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void findsASkillById() {
        assertThat(catalog.find(NEXT_JS)).contains(new Skill(NEXT_JS, "Next.js", NODE_JS));
        assertThat(catalog.find(JAVASCRIPT)).contains(new Skill(JAVASCRIPT, "JavaScript", null));
    }

    @Test
    void findsNothingForAnUnknownId() {
        assertThat(catalog.find(UNKNOWN)).isEmpty();
    }

    @Test
    void listsAncestorsNearestFirst() {
        assertThat(catalog.ancestors(NEXT_JS)).hasValueSatisfying(ancestors ->
                assertThat(ancestors).extracting(Skill::name).containsExactly("Node.js", "JavaScript"));
    }

    @Test
    void givesATopLevelSkillNoAncestors() {
        assertThat(catalog.ancestors(JAVASCRIPT)).hasValueSatisfying(ancestors -> assertThat(ancestors).isEmpty());
    }

    @Test
    void findsNoAncestorsForAnUnknownId() {
        assertThat(catalog.ancestors(UNKNOWN)).isEmpty();
    }

    @Test
    void searchesByNameIgnoringCaseAndPunctuation() {
        assertThat(catalog.search("nodejs")).extracting(Skill::name).containsExactly("Node.js");
        assertThat(catalog.search("SPRINGBOOT")).extracting(Skill::name).containsExactly("Spring Boot");
    }

    @Test
    void searchPutsAnExactNameBeforeNamesThatOnlyStartWithIt() {
        assertThat(catalog.search("java")).extracting(Skill::name).containsExactly("Java", "JavaScript");
        assertThat(catalog.search("react")).extracting(Skill::name)
                .containsExactlyInAnyOrder("React.js", "React Native");
    }

    @Test
    void searchKeepsPlusAndHashSoThatCSharpAndCPlusPlusAreNotTheSame() {
        assertThat(catalog.search("C#")).extracting(Skill::name).containsExactly("C#");
        assertThat(catalog.search("c++")).extracting(Skill::name).containsExactly("C++");
    }

    @Test
    void searchFindsPartOfAName() {
        assertThat(catalog.search("postgres")).extracting(Skill::name).containsExactly("PostgreSQL");
    }

    @Test
    void searchToleratesOneTypo() {
        assertThat(catalog.search("Pytohn")).extracting(Skill::name).containsExactly("Python");
    }

    @Test
    void searchDoesNotFindShortTextInsideOtherNames() {
        // "go" is inside MongoDB, but only names that start with it count
        assertThat(catalog.search("go")).extracting(Skill::name).containsExactly("Golang", "Google Cloud");
    }

    @Test
    void searchFindsNothingForASkillThatIsNotThere() {
        assertThat(catalog.search("Rust")).isEmpty();
        assertThat(catalog.search("  ")).isEmpty();
    }

    @Test
    void searchReturnsAtMostTenSkills() {
        assertThat(catalog.search("e")).hasSizeLessThanOrEqualTo(10);
    }

    @Test
    void refusesASkillThatIsItsOwnParent() {
        setParent(JAVASCRIPT, JAVASCRIPT);

        assertThatThrownBy(() -> new SkillCatalog(jdbc))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith("JavaScript -> JavaScript");
    }

    @Test
    void namesOnlyTheSkillsThatFormTheCycle() {
        // Next.js hangs below the cycle without being part of it
        setParent(JAVASCRIPT, NODE_JS);

        assertThatThrownBy(() -> new SkillCatalog(jdbc))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JavaScript")
                .hasMessageContaining("Node.js")
                .hasMessageNotContaining("Next.js");
    }

    private void setParent(int id, int parentId) {
        jdbc.sql("update skills set parent_id = ? where id = ?").params(parentId, id).update();
    }
}
