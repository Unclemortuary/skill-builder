package com.skillbuilder.learning;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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

/** Ticking and unticking a step of the path. Every test has its own accounts. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class LearningApiTest {

    private static final int JAVASCRIPT = 7;
    private static final int NODE_JS = 33;
    private static final int POSTGRESQL = 14;
    /** JavaScript and Node.js, without a role or stack. */
    private static final String NODE_GOAL = "{\"roleIds\": [], \"stackIds\": [], \"skillIds\": [7, 33]}";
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
    void aTickAddsTheSkillToTheProfileAsBasicWithoutYears() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);

        HttpResponse<String> response = user.tick(JAVASCRIPT);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(user.profile()).containsExactly("JavaScript BASIC 0 LEARNING");
    }

    @Test
    void answersWithThePathAsItIsAfterTheTickAndTheNextStep() throws Exception {
        User user = new User();
        // Of the role only Java is kept, of the stack only TypeScript
        user.saveGoal("{\"roleIds\": [\"java-developer\"], \"stackIds\": [\"t3\"], \"skillIds\": [56, 7, 26]}");

        HttpResponse<String> response = user.tick(JAVASCRIPT);

        // The tick does not move the stack ahead of the role, so the next step is still in the role
        assertThat(json(response.body())).isEqualTo(json("""
                {"path": {"complete": false, "groups": [
                    {"id": "role:java-developer", "type": "ROLE", "name": "Java Developer", "steps": [
                        {"skillId": 56, "name": "Java", "parentId": null, "learned": false, "mandatoryFor": []}
                    ]},
                    {"id": "stack:t3", "type": "STACK", "name": "T3", "steps": [
                        {"skillId": 7, "name": "JavaScript", "parentId": null, "learned": true, "mandatoryFor": [26]},
                        {"skillId": 26, "name": "TypeScript", "parentId": 7, "learned": false, "mandatoryFor": []}
                    ]}
                ]},
                "nextStep": {"skillId": 56, "name": "Java", "groupId": "role:java-developer"}}
                """));
    }

    @Test
    void hasNoNextStepOnceTheLastStepIsTicked() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.tick(JAVASCRIPT);

        JsonNode answer = json(user.tick(NODE_JS).body());

        assertThat(answer.get("path").get("complete").booleanValue()).isTrue();
        assertThat(answer.get("nextStep").isNull()).isTrue();
    }

    @Test
    void anUntickRemovesTheSkillAndAnswersWithThePathAndTheNextStep() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.tick(JAVASCRIPT);

        HttpResponse<String> response = user.untick(JAVASCRIPT);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(user.profile()).isEmpty();
        assertThat(json(response.body()).get("path")).isEqualTo(user.path());
        assertThat(json(response.body()).get("nextStep"))
                .isEqualTo(json("{\"skillId\": 7, \"name\": \"JavaScript\", \"groupId\": \"skill:33\"}"));
    }

    @Test
    void allowsAChildBeforeItsParentAndKeepsItWhenTheParentIsUnticked() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);

        assertThat(user.tick(NODE_JS).statusCode()).isEqualTo(200);
        user.tick(JAVASCRIPT);
        assertThat(user.untick(JAVASCRIPT).statusCode()).isEqualTo(200);

        assertThat(user.profile()).containsExactly("Node.js BASIC 0 LEARNING");
    }

    @Test
    void repeatingATickOrAnUntickChangesNothing() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);

        String ticked = user.tick(JAVASCRIPT).body();
        HttpResponse<String> tickedAgain = user.tick(JAVASCRIPT);

        assertThat(tickedAgain.statusCode()).isEqualTo(200);
        assertThat(tickedAgain.body()).isEqualTo(ticked);
        assertThat(user.profile()).containsExactly("JavaScript BASIC 0 LEARNING");

        String unticked = user.untick(JAVASCRIPT).body();
        HttpResponse<String> untickedAgain = user.untick(JAVASCRIPT);

        assertThat(untickedAgain.statusCode()).isEqualTo(200);
        assertThat(untickedAgain.body()).isEqualTo(unticked);
        assertThat(user.profile()).isEmpty();
    }

    @Test
    void keepsOneRowForTwoTicksArrivingAtOnce() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        HttpRequest tick = user.request(learnedPath(JAVASCRIPT)).PUT(BodyPublishers.noBody()).build();

        CompletableFuture<HttpResponse<String>> first = client.sendAsync(tick, BodyHandlers.ofString());
        CompletableFuture<HttpResponse<String>> second = client.sendAsync(tick, BodyHandlers.ofString());

        assertThat(List.of(first.get().statusCode(), second.get().statusCode())).containsExactly(200, 200);
        assertThat(user.profile()).containsExactly("JavaScript BASIC 0 LEARNING");
    }

    @Test
    void aTickLeavesASkillOfTheProfileAsItIs() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.addSkill(JAVASCRIPT);

        assertThat(user.tick(JAVASCRIPT).statusCode()).isEqualTo(200);

        assertThat(user.profile()).containsExactly("JavaScript EXPERT 9 PROFILE");
    }

    @Test
    void refusesToUntickASkillThatWasAddedByHand() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.addSkill(JAVASCRIPT);

        HttpResponse<String> response = user.untick(JAVASCRIPT);

        assertConflict(response, "Remove this skill in your skills profile.");
        assertThat(user.profile()).containsExactly("JavaScript EXPERT 9 PROFILE");
    }

    @Test
    void refusesToUntickATickedSkillThatWasEditedByHand() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.tick(JAVASCRIPT);
        user.editSkill(JAVASCRIPT);

        HttpResponse<String> response = user.untick(JAVASCRIPT);

        assertConflict(response, "Remove this skill in your skills profile.");
        assertThat(user.profile()).containsExactly("JavaScript ADVANCED 3 PROFILE");
    }

    @Test
    void showsATickedSkillThatWasRemovedByHandAsNotLearned() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.tick(JAVASCRIPT);

        user.removeSkill(JAVASCRIPT);

        assertThat(user.path().get("groups").get(0).get("steps").get(0).get("learned").booleanValue()).isFalse();
    }

    /** PostgreSQL is in the catalog but not in the goal, and there is no skill 999999. */
    @ParameterizedTest
    @ValueSource(ints = {POSTGRESQL, 999999})
    void refusesASkillThatIsNotAStepOfThePath(int skillId) throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);

        assertConflict(user.tick(skillId), "This skill is not in your learning path.");
        assertConflict(user.untick(skillId), "This skill is not in your learning path.");
        assertThat(user.profile()).isEmpty();
    }

    @Test
    void refusesToUntickASkillThatLeftThePathWithAGoalChange() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.tick(JAVASCRIPT);
        user.replaceGoal("{\"roleIds\": [], \"stackIds\": [], \"skillIds\": [56]}");

        HttpResponse<String> response = user.untick(JAVASCRIPT);

        assertConflict(response, "This skill is not in your learning path.");
        assertThat(user.profile()).containsExactly("JavaScript BASIC 0 LEARNING");
    }

    @Test
    void answers404WithoutAGoalAndChangesNothing() throws Exception {
        User user = new User();
        user.addSkill(POSTGRESQL);

        HttpResponse<String> tick = user.tick(JAVASCRIPT);

        assertThat(tick.statusCode()).isEqualTo(404);
        assertThat(tick.headers().firstValue("content-type")).contains("application/problem+json");
        assertThat(user.untick(POSTGRESQL).statusCode()).isEqualTo(404);
        assertThat(user.profile()).containsExactly("PostgreSQL EXPERT 9 PROFILE");
    }

    @Test
    void changesOnlyTheUsersOwnProfile() throws Exception {
        User owner = new User();
        owner.saveGoal(NODE_GOAL);
        owner.tick(JAVASCRIPT);
        User other = new User();
        other.saveGoal(NODE_GOAL);

        assertThat(other.untick(JAVASCRIPT).statusCode()).isEqualTo(200);
        other.tick(NODE_JS);

        assertThat(owner.profile()).containsExactly("JavaScript BASIC 0 LEARNING");
        assertThat(other.profile()).containsExactly("Node.js BASIC 0 LEARNING");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUT", "DELETE"})
    void answers401WithoutASession(String method) throws Exception {
        String csrfToken = UUID.randomUUID().toString();
        HttpRequest.Builder request = anonymousRequest(learnedPath(JAVASCRIPT))
                .header("Cookie", "XSRF-TOKEN=" + csrfToken)
                .header("X-XSRF-TOKEN", csrfToken)
                .method(method, BodyPublishers.noBody());

        assertThat(send(request).statusCode()).isEqualTo(401);
    }

    @ParameterizedTest
    @CsvSource({"PUT, 33", "DELETE, 7"})
    void answers403WithoutTheCsrfTokenAndChangesNothing(String method, int skillId) throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        user.tick(JAVASCRIPT);
        HttpRequest.Builder request = anonymousRequest(learnedPath(skillId))
                .header("Cookie", "session=" + user.session)
                .method(method, BodyPublishers.noBody());

        assertThat(send(request).statusCode()).isEqualTo(403);
        assertThat(user.profile()).containsExactly("JavaScript BASIC 0 LEARNING");
    }

    /** A signed-in account. Signing in itself is covered by the account tests. */
    private class User {

        private final UUID id = UUID.randomUUID();
        private final String session = sessionJwt(id);
        private final String csrfToken = UUID.randomUUID().toString();

        User() {
            jdbc.sql("insert into accounts (id, email) values (?, ?)").params(id, id + "@example.com").update();
        }

        HttpResponse<String> tick(int skillId) throws IOException, InterruptedException {
            return send(request(learnedPath(skillId)).PUT(BodyPublishers.noBody()));
        }

        HttpResponse<String> untick(int skillId) throws IOException, InterruptedException {
            return send(request(learnedPath(skillId)).DELETE());
        }

        JsonNode path() throws IOException, InterruptedException {
            return json(send(request("/api/path").GET()).body());
        }

        /** Each skill as "name level years source", sorted by name. */
        List<String> profile() throws IOException, InterruptedException {
            return json(send(request("/api/profile/skills").GET()).body()).values().stream()
                    .map(skill -> "%s %s %d %s".formatted(skill.get("name").stringValue(),
                            skill.get("level").stringValue(), skill.get("years").intValue(),
                            skill.get("source").stringValue()))
                    .toList();
        }

        void saveGoal(String goal) throws IOException, InterruptedException {
            assertThat(send(request("/api/goal").POST(BodyPublishers.ofString(goal))).statusCode()).isEqualTo(201);
        }

        void replaceGoal(String goal) throws IOException, InterruptedException {
            assertThat(send(request("/api/goal").PUT(BodyPublishers.ofString(goal))).statusCode()).isEqualTo(200);
        }

        /** By hand, as an expert of 9 years. */
        void addSkill(int skillId) throws IOException, InterruptedException {
            String skill = "{\"skillId\": %d, \"level\": \"EXPERT\", \"years\": 9}".formatted(skillId);
            assertThat(send(request("/api/profile/skills").POST(BodyPublishers.ofString(skill))).statusCode())
                    .isEqualTo(201);
        }

        /** By hand, to advanced with 3 years. */
        void editSkill(int skillId) throws IOException, InterruptedException {
            String skill = "{\"level\": \"ADVANCED\", \"years\": 3}";
            assertThat(send(request("/api/profile/skills/" + skillId).PUT(BodyPublishers.ofString(skill))).statusCode())
                    .isEqualTo(200);
        }

        void removeSkill(int skillId) throws IOException, InterruptedException {
            assertThat(send(request("/api/profile/skills/" + skillId).DELETE()).statusCode()).isEqualTo(204);
        }

        HttpRequest.Builder request(String path) {
            return anonymousRequest(path)
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("X-XSRF-TOKEN", csrfToken);
        }
    }

    private static String learnedPath(int skillId) {
        return "/api/learning/steps/" + skillId + "/learned";
    }

    private HttpRequest.Builder anonymousRequest(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), BodyHandlers.ofString());
    }

    private static void assertConflict(HttpResponse<String> response, String message) {
        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.headers().firstValue("content-type")).contains("application/problem+json");
        assertThat(json(response.body()).get("detail").stringValue()).isEqualTo(message);
    }

    private static JsonNode json(String text) {
        return JsonMapper.shared().readTree(text);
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
