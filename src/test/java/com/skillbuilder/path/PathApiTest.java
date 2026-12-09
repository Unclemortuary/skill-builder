package com.skillbuilder.path;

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

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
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

/** GET /api/path, on a goal and a profile saved through their own endpoints. Every test has its own accounts. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class PathApiTest {

    private static final String PATH = "/api/path";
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
    void answers401WithoutASession() throws Exception {
        assertThat(send(anonymousRequest(PATH).GET()).statusCode()).isEqualTo(401);
    }

    @Test
    void answers404WithoutAGoal() throws Exception {
        HttpResponse<String> response = new User().path();

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("content-type")).contains("application/problem+json");
    }

    @Test
    void groupsTheSavedGoalByItsRolesAndStacks() throws Exception {
        User user = new User();
        // Of the role only Java is kept, of the stack only TypeScript
        user.saveGoal("{\"roleIds\": [\"java-developer\"], \"stackIds\": [\"t3\"], \"skillIds\": [56, 7, 26]}");

        HttpResponse<String> response = user.path();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response.body())).isEqualTo(json("""
                {"complete": false, "groups": [
                    {"id": "role:java-developer", "type": "ROLE", "name": "Java Developer", "steps": [
                        {"skillId": 56, "name": "Java", "parentId": null, "learned": false, "mandatoryFor": []}
                    ]},
                    {"id": "stack:t3", "type": "STACK", "name": "T3", "steps": [
                        {"skillId": 7, "name": "JavaScript", "parentId": null, "learned": false, "mandatoryFor": [26]},
                        {"skillId": 26, "name": "TypeScript", "parentId": 7, "learned": false, "mandatoryFor": []}
                    ]}
                ]}
                """));
    }

    @Test
    void showsAProfileChangeOnTheNextRequest() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        assertThat(learned(user)).containsExactly(false, false);

        user.addSkill(33);

        assertThat(learned(user)).containsExactly(false, true);
        assertThat(json(user.path().body()).get("complete").booleanValue()).isFalse();

        user.addSkill(7);

        assertThat(learned(user)).containsExactly(true, true);
        assertThat(json(user.path().body()).get("complete").booleanValue()).isTrue();
    }

    @Test
    void putsTheGroupWithMoreOfItsSkillsInTheProfileFirst() throws Exception {
        User user = new User();
        // Of the role only Java is kept, of the stack only TypeScript
        user.saveGoal("{\"roleIds\": [\"java-developer\"], \"stackIds\": [\"t3\"], \"skillIds\": [56, 7, 26]}");

        user.addSkill(7);

        assertThat(json(user.path().body()).get("groups").values())
                .extracting(group -> group.get("id").stringValue())
                .containsExactly("stack:t3", "role:java-developer");
    }

    @Test
    void usesOnlyTheUsersOwnGoalAndProfile() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        User other = new User();
        other.addSkill(7);

        assertThat(learned(user)).containsExactly(false, false);
        assertThat(other.path().statusCode()).isEqualTo(404);
    }

    /** As after a catalog change that gives a skill of a saved goal a parent the goal does not have. */
    @Test
    void showsAParentThatTheSavedGoalLacks() throws Exception {
        User user = new User();
        user.saveGoal(NODE_GOAL);
        jdbc.sql("delete from goal_skills where account_id = ? and skill_id = 7").param(user.id).update();

        HttpResponse<String> response = user.path();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response.body()).get("groups").get(0).get("steps").values())
                .extracting(step -> step.get("name").stringValue())
                .containsExactly("JavaScript", "Node.js");
    }

    /** Of the steps of the only group. */
    private List<Boolean> learned(User user) throws IOException, InterruptedException {
        JsonNode steps = json(user.path().body()).get("groups").get(0).get("steps");
        return steps.values().stream().map(step -> step.get("learned").booleanValue()).toList();
    }

    /** A signed-in account. Signing in itself is covered by the account tests. */
    private class User {

        private final UUID id = UUID.randomUUID();
        private final String session = sessionJwt(id);
        private final String csrfToken = UUID.randomUUID().toString();

        User() {
            jdbc.sql("insert into accounts (id, email) values (?, ?)").params(id, id + "@example.com").update();
        }

        HttpResponse<String> path() throws IOException, InterruptedException {
            return send(request(PATH).GET());
        }

        void saveGoal(String goal) throws IOException, InterruptedException {
            assertThat(send(request("/api/goal").POST(BodyPublishers.ofString(goal))).statusCode()).isEqualTo(201);
        }

        void addSkill(int skillId) throws IOException, InterruptedException {
            String skill = "{\"skillId\": %d, \"level\": \"BASIC\", \"years\": 0}".formatted(skillId);
            assertThat(send(request("/api/profile/skills").POST(BodyPublishers.ofString(skill))).statusCode())
                    .isEqualTo(201);
        }

        private HttpRequest.Builder request(String path) {
            return anonymousRequest(path)
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("X-XSRF-TOKEN", csrfToken);
        }
    }

    private HttpRequest.Builder anonymousRequest(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), BodyHandlers.ofString());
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
