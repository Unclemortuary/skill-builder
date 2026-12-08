package com.skillbuilder.goal;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** POST /api/goal/preview, with the catalog, roles and stacks of the migrations. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class GoalPreviewApiTest {

    private static final String PREVIEW = "/api/goal/preview";
    private static final byte[] KEY = randomKey();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry registry) {
        registry.add("skillbuilder.jwt-key", () -> Base64.getEncoder().encodeToString(KEY));
    }

    @Test
    void addsTheParentsOfAPickedSkillAndSaysWhatNeedsEachSkill() throws Exception {
        HttpResponse<String> response = preview("[]", "[]", "[113]");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response.body())).isEqualTo(json("""
                {"roles": [], "stacks": [], "skills": [
                    {"skillId": 7, "name": "JavaScript", "parentId": null, "mandatoryFor": [33, 113]},
                    {"skillId": 33, "name": "Node.js", "parentId": 7, "mandatoryFor": [113]},
                    {"skillId": 113, "name": "Next.js", "parentId": 33, "mandatoryFor": []}
                ]}
                """));
    }

    @Test
    void listsEachSkillOnceWhenAPickRepeatsOrIsTheParentOfAnother() throws Exception {
        HttpResponse<String> response = preview("[]", "[]", "[7, 113, 113]");

        assertThat(response.body()).isEqualTo(preview("[]", "[]", "[113]").body());
    }

    @Test
    void addsTheSkillsOfAStackAndTheirParentsOrderedByDepthThenName() throws Exception {
        HttpResponse<String> response = preview("[]", "[\"t3\"]", "[]");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response.body()).get("stacks")).isEqualTo(json("[{\"id\": \"t3\", \"name\": \"T3\"}]"));
        assertThat(skillNames(response))
                .containsExactly("CSS", "JavaScript", "Node.js", "Tailwind", "TypeScript", "Next.js");
    }

    @Test
    void addsTheSkillsOfARoleAndTheirParents() throws Exception {
        HttpResponse<String> response = preview("[\"nodejs-developer\"]", "[]", "[]");

        assertThat(json(response.body()).get("roles"))
                .isEqualTo(json("[{\"id\": \"nodejs-developer\", \"name\": \"Node.js Developer\"}]"));
        assertThat(json(response.body()).get("stacks")).isEmpty();
        // Mapped: Node.js, Express.js, Nest.js, TypeScript, MongoDB, REST API. The rest are parents
        assertThat(skillNames(response)).containsExactly(
                "API", "JavaScript", "NoSQL",
                "MongoDB", "Node.js", "REST API", "TypeScript",
                "Express.js", "Nest.js");
    }

    @Test
    void listsASkillOnceWhenARoleAStackAndAPickBringIt() throws Exception {
        // Node.js and TypeScript come from the role, Next.js and TypeScript from the stack
        HttpResponse<String> response = preview("[\"nodejs-developer\"]", "[\"t3\"]", "[113]");

        assertThat(skillNames(response))
                .contains("Next.js", "Node.js", "TypeScript")
                .doesNotHaveDuplicates();
    }

    @Test
    void ordersRolesStacksAndSkillsByNameIgnoringCaseAndUsesARepeatedPickOnce() throws Exception {
        HttpResponse<String> response = preview(
                "[\"java-developer\", \"ios-developer\", \"java-developer\"]",
                "[\"pydata\", \"pern\", \"pern\"]",
                "[]");

        assertThat(json(response.body()).get("roles").values())
                .extracting(role -> role.get("name").stringValue())
                .containsExactly("iOS Developer", "Java Developer");
        assertThat(json(response.body()).get("stacks").values())
                .extracting(stack -> stack.get("name").stringValue())
                .containsExactly("PERN", "PyData");
        // Both roles bring REST API and Git
        assertThat(skillNames(response)).doesNotHaveDuplicates().containsSubsequence("Git", "iOS", "Java");
    }

    @Test
    void givesEveryUserTheSameAnswerWhateverTheirProfileHolds() throws Exception {
        User learner = newUser();
        jdbc.sql("insert into user_skills (account_id, skill_id, level, years) values (?, 7, 'EXPERT', 9)")
                .param(learner.id)
                .update();
        String picks = picks("[\"fullstack-developer\"]", "[\"t3\"]", "[113]");

        String first = learner.preview(picks).body();

        assertThat(learner.preview(picks).body()).isEqualTo(first);
        assertThat(newUser().preview(picks).body()).isEqualTo(first);
        assertThat(first).contains("JavaScript");
    }

    @Test
    void writesNothing() throws Exception {
        User user = newUser();
        List<String> before = databaseRows();

        assertThat(user.preview(picks("[\"java-developer\"]", "[\"t3\"]", "[113]")).statusCode()).isEqualTo(200);

        assertThat(databaseRows()).isEqualTo(before);
    }

    @Test
    void refusesThreeEmptyLists() throws Exception {
        HttpResponse<String> response = preview("[]", "[]", "[]");

        assertProblem(response);
        assertThat(json(response.body()).get("detail").stringValue())
                .isEqualTo("pick at least one role, stack or skill");
    }

    @Test
    void listsEveryUnknownIdUnderItsFieldAndReturnsNoSkills() throws Exception {
        HttpResponse<String> response = preview(
                "[\"astronaut\", \"java-developer\", \"pilot\"]", "[\"nope\"]", "[99999, 113, 88888, 99999]");

        assertProblem(response);
        assertThat(json(response.body()).get("errors")).isEqualTo(json("""
                [
                    {"field": "roleIds", "message": "Unknown ids: astronaut, pilot."},
                    {"field": "stackIds", "message": "Unknown ids: nope."},
                    {"field": "skillIds", "message": "Unknown ids: 99999, 88888."}
                ]
                """));
        assertThat(json(response.body()).has("skills")).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"stackIds": [], "skillIds": [7]}                                   | roleIds
            {"roleIds": [], "skillIds": [7]}                                    | stackIds
            {"roleIds": [], "stackIds": ["t3"]}                                 | skillIds
            {}                                                                  | roleIds stackIds skillIds
            {"roleIds": "java-developer", "stackIds": [], "skillIds": []}       | roleIds
            {"roleIds": [], "stackIds": null, "skillIds": [7]}                  | stackIds
            {"roleIds": [], "stackIds": [], "skillIds": 7}                      | skillIds
            {"roleIds": [1], "stackIds": [], "skillIds": []}                    | roleIds
            {"roleIds": [], "stackIds": ["t3", null], "skillIds": []}           | stackIds
            {"roleIds": [], "stackIds": [], "skillIds": ["113"]}                | skillIds
            {"roleIds": [], "stackIds": [], "skillIds": [113.5]}                | skillIds
            {"roleIds": [], "stackIds": [], "skillIds": [99999999999]}          | skillIds
            """)
    void namesTheFieldsThatAreMissingOrOfTheWrongType(String body, String failingFields) throws Exception {
        HttpResponse<String> response = newUser().preview(body);

        assertProblem(response);
        assertThat(json(response.body()).get("errors").values())
                .extracting(error -> error.get("field").stringValue())
                .containsExactly(failingFields.split(" "));
    }

    @Test
    void answers401WithoutASession() throws Exception {
        String csrfToken = UUID.randomUUID().toString();

        HttpResponse<String> response = send(request()
                .header("Cookie", "XSRF-TOKEN=" + csrfToken)
                .header("X-XSRF-TOKEN", csrfToken)
                .POST(BodyPublishers.ofString(picks("[]", "[]", "[113]"))));

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void answers403WithoutTheCsrfToken() throws Exception {
        HttpResponse<String> response = send(request()
                .header("Cookie", "session=" + newUser().session)
                .POST(BodyPublishers.ofString(picks("[]", "[]", "[113]"))));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    /** A signed-in account. Signing in itself is covered by the account tests. */
    private class User {

        private final UUID id = UUID.randomUUID();
        private final String session = sessionJwt(id);

        HttpResponse<String> preview(String body) throws IOException, InterruptedException {
            String csrfToken = UUID.randomUUID().toString();
            return send(request()
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("X-XSRF-TOKEN", csrfToken)
                    .POST(BodyPublishers.ofString(body)));
        }
    }

    private User newUser() {
        User user = new User();
        jdbc.sql("insert into accounts (id, email) values (?, ?)")
                .params(user.id, user.id + "@example.com")
                .update();
        return user;
    }

    /** The picks of a new user. */
    private HttpResponse<String> preview(String roleIds, String stackIds, String skillIds)
            throws IOException, InterruptedException {
        return newUser().preview(picks(roleIds, stackIds, skillIds));
    }

    private static String picks(String roleIds, String stackIds, String skillIds) {
        return "{\"roleIds\": %s, \"stackIds\": %s, \"skillIds\": %s}".formatted(roleIds, stackIds, skillIds);
    }

    /** Every row of every table, with the transaction that last wrote it. */
    private List<String> databaseRows() {
        List<String> tables = jdbc.sql("select tablename from pg_tables where schemaname = 'public' order by 1")
                .query(String.class)
                .list();
        List<String> rows = new ArrayList<>();
        for (String table : tables) {
            rows.addAll(jdbc.sql("select '" + table + " ' || xmin || ' ' || t::text from " + table + " t order by 1")
                    .query(String.class)
                    .list());
        }
        return rows;
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + PREVIEW))
                .header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), BodyHandlers.ofString());
    }

    private static JsonNode json(String text) {
        return JsonMapper.shared().readTree(text);
    }

    private static List<String> skillNames(HttpResponse<String> response) {
        return json(response.body()).get("skills").values().stream()
                .map(skill -> skill.get("name").stringValue())
                .toList();
    }

    private static void assertProblem(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("content-type")).contains("application/problem+json");
    }

    private static String sessionJwt(UUID accountId) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(accountId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        return NimbusJwtEncoder.withSecretKey(new SecretKeySpec(KEY, "HmacSHA256")).build()
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static byte[] randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
}
