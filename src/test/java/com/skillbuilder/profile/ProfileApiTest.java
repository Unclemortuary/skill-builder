package com.skillbuilder.profile;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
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
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The /api/profile/skills endpoints. Every test has its own accounts, so none sees another one's data. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class ProfileApiTest {

    private static final String SKILLS = "/api/profile/skills";
    private static final String POSTGRESQL_PATH = SKILLS + "/14";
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
    void aNewUserHasAnEmptyProfile() throws Exception {
        HttpResponse<String> response = newUser().get();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("[]");
    }

    @Test
    void addsASkillWithTheNameAndParentOfTheCatalog() throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.add(14, "ADVANCED", 5);

        Map<String, Object> postgresql = Map.of("skillId", 14, "name", "PostgreSQL", "parentId", 92,
                "level", "ADVANCED", "years", 5, "source", "PROFILE");
        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(object(response)).isEqualTo(postgresql);
        assertThat(user.skills()).containsExactly(postgresql);
    }

    @Test
    void addsOnlyTheChosenSkillAndNotItsParents() throws Exception {
        User user = newUser();

        // Next.js is below Node.js, which is below JavaScript
        user.add(113, "BASIC", 1);

        assertThat(user.skills()).extracting(skill -> skill.get("skillId")).containsExactly(113);
    }

    @Test
    void listsSkillsSortedByNameIgnoringCase() throws Exception {
        User user = newUser();
        for (int skill : new int[] {26, 56, 17, 111, 104}) {
            user.add(skill, "BASIC", 1);
        }

        assertThat(user.skills()).extracting(skill -> skill.get("name"))
                .containsExactly(".NET", "AWS", "iOS", "Java", "TypeScript");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 50})
    void acceptsTheLowestAndHighestYears(int years) throws Exception {
        assertThat(newUser().add(14, "EXPERT", years).statusCode()).isEqualTo(201);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"level":"BASIC","years":1}                          | skillId
            {"skillId":999999,"level":"BASIC","years":1}         | skillId
            {"skillId":"14","level":"BASIC","years":1}           | skillId
            {"skillId":14,"years":1}                             | level
            {"skillId":14,"level":"GURU","years":1}              | level
            {"skillId":14,"level":1,"years":1}                   | level
            {"skillId":14,"level":"BASIC"}                       | years
            {"skillId":14,"level":"BASIC","years":null}          | years
            {"skillId":14,"level":"BASIC","years":-1}            | years
            {"skillId":14,"level":"BASIC","years":51}            | years
            {"skillId":14,"level":"BASIC","years":2.5}           | years
            {"skillId":14,"level":"BASIC","years":"5"}           | years
            {}                                                   | skillId level years
            """)
    void refusesAnInvalidSkillAndSavesNothing(String body, String failingFields) throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.post(body);

        assertValidationProblem(response, failingFields.split(" "));
        assertThat(user.skills()).isEmpty();
    }

    @Test
    void refusesABodyThatIsNotJson() throws Exception {
        assertThat(newUser().post("not json").statusCode()).isEqualTo(400);
    }

    @Test
    void refusesASkillThatIsAlreadyInTheProfile() throws Exception {
        User user = newUser();
        user.add(14, "BASIC", 1);

        HttpResponse<String> response = user.add(14, "EXPERT", 10);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(user.skills()).singleElement()
                .satisfies(skill -> assertThat(skill).containsEntry("level", "BASIC").containsEntry("years", 1));
    }

    @Test
    void keepsOneOfTwoAddsArrivingAtOnce() throws Exception {
        User user = newUser();
        HttpRequest add = user.request(SKILLS)
                .POST(BodyPublishers.ofString("{\"skillId\":14,\"level\":\"BASIC\",\"years\":1}"))
                .build();

        CompletableFuture<HttpResponse<String>> first = client.sendAsync(add, BodyHandlers.ofString());
        CompletableFuture<HttpResponse<String>> second = client.sendAsync(add, BodyHandlers.ofString());

        assertThat(List.of(first.get().statusCode(), second.get().statusCode()))
                .containsExactlyInAnyOrder(201, 409);
        assertThat(user.skills()).hasSize(1);
    }

    @Test
    void changesTheLevelAndYearsOfASkill() throws Exception {
        User user = newUser();
        user.add(14, "BASIC", 1);
        OffsetDateTime addedAt = updatedAt(user);

        HttpResponse<String> response = user.put(POSTGRESQL_PATH, "{\"level\":\"EXPERT\",\"years\":7}");

        Map<String, Object> changed = Map.of("skillId", 14, "name", "PostgreSQL", "parentId", 92,
                "level", "EXPERT", "years", 7, "source", "PROFILE");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(object(response)).isEqualTo(changed);
        assertThat(user.skills()).containsExactly(changed);
        assertThat(updatedAt(user)).isAfter(addedAt);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"years":7}                       | level
            {"level":"GURU","years":7}        | level
            {"level":"EXPERT"}                | years
            {"level":"EXPERT","years":51}     | years
            {}                                | level years
            """)
    void refusesAnInvalidChangeAndKeepsTheSkill(String body, String failingFields) throws Exception {
        User user = newUser();
        user.add(14, "BASIC", 1);

        HttpResponse<String> response = user.put(POSTGRESQL_PATH, body);

        assertValidationProblem(response, failingFields.split(" "));
        assertThat(user.skills()).singleElement()
                .satisfies(skill -> assertThat(skill).containsEntry("level", "BASIC").containsEntry("years", 1));
    }

    @Test
    void anEditByHandMakesALearnedSkillOneOfTheProfile() throws Exception {
        User user = newUser();
        addLearned(user);
        assertThat(user.skills()).singleElement()
                .satisfies(skill -> assertThat(skill).containsEntry("source", "LEARNING"));

        HttpResponse<String> response = user.put(POSTGRESQL_PATH, "{\"level\":\"BASIC\",\"years\":0}");

        assertThat(object(response)).containsEntry("source", "PROFILE");
        assertThat(user.skills()).singleElement()
                .satisfies(skill -> assertThat(skill).containsEntry("source", "PROFILE"));
    }

    @Test
    void removesALearnedSkill() throws Exception {
        User user = newUser();
        addLearned(user);

        assertThat(user.delete(POSTGRESQL_PATH).statusCode()).isEqualTo(204);
        assertThat(user.skills()).isEmpty();
    }

    @Test
    void removesASkill() throws Exception {
        User user = newUser();
        user.add(14, "BASIC", 1);

        HttpResponse<String> response = user.delete(POSTGRESQL_PATH);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(user.skills()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {SKILLS + "/14", SKILLS + "/999999", SKILLS + "/abc"})
    void answers404ForASkillThatIsNotInTheProfile(String path) throws Exception {
        User user = newUser();

        assertThat(user.put(path, "{\"level\":\"EXPERT\",\"years\":7}").statusCode()).isEqualTo(404);
        assertThat(user.delete(path).statusCode()).isEqualTo(404);
        assertThat(user.skills()).isEmpty();
    }

    @Test
    void hidesTheSkillsOfOtherUsers() throws Exception {
        User owner = newUser();
        owner.add(14, "BASIC", 1);
        User other = newUser();

        assertThat(other.skills()).isEmpty();
        assertThat(other.put(POSTGRESQL_PATH, "{\"level\":\"EXPERT\",\"years\":7}").statusCode()).isEqualTo(404);
        assertThat(other.delete(POSTGRESQL_PATH).statusCode()).isEqualTo(404);
        assertThat(owner.skills()).singleElement()
                .satisfies(skill -> assertThat(skill).containsEntry("level", "BASIC").containsEntry("years", 1));
    }

    @ParameterizedTest
    @CsvSource({
            "GET,    /api/profile/skills",
            "POST,   /api/profile/skills",
            "PUT,    /api/profile/skills/14",
            "DELETE, /api/profile/skills/14"})
    void answers401WithoutASession(String method, String path) throws Exception {
        String csrfToken = UUID.randomUUID().toString();
        HttpRequest.Builder request = anonymousRequest(path)
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + csrfToken)
                .header("X-XSRF-TOKEN", csrfToken)
                .method(method, BodyPublishers.ofString("{}"));

        assertThat(send(request).statusCode()).isEqualTo(401);
    }

    @ParameterizedTest
    @CsvSource({
            "POST,   /api/profile/skills",
            "PUT,    /api/profile/skills/14",
            "DELETE, /api/profile/skills/14"})
    void answers403WithoutTheCsrfTokenAndChangesNothing(String method, String path) throws Exception {
        User user = newUser();
        user.add(14, "BASIC", 1);
        HttpRequest.Builder request = anonymousRequest(path)
                .header("Content-Type", "application/json")
                .header("Cookie", "session=" + user.session)
                .method(method, BodyPublishers.ofString("{\"skillId\":56,\"level\":\"EXPERT\",\"years\":7}"));

        assertThat(send(request).statusCode()).isEqualTo(403);
        assertThat(user.skills()).singleElement()
                .satisfies(skill -> assertThat(skill).containsEntry("skillId", 14).containsEntry("level", "BASIC"));
    }

    /** A signed-in account. Signing in itself is covered by the account tests. */
    private class User {

        private final UUID id = UUID.randomUUID();
        private final String session = sessionJwt(id);
        private final String csrfToken = UUID.randomUUID().toString();

        HttpResponse<String> get() throws IOException, InterruptedException {
            return send(request(SKILLS).GET());
        }

        List<Map<String, Object>> skills() throws IOException, InterruptedException {
            return JsonMapper.shared().readValue(get().body(), new TypeReference<>() {
            });
        }

        HttpResponse<String> add(int skillId, String level, int years) throws IOException, InterruptedException {
            return post("{\"skillId\":%d,\"level\":\"%s\",\"years\":%d}".formatted(skillId, level, years));
        }

        HttpResponse<String> post(String body) throws IOException, InterruptedException {
            return send(request(SKILLS).POST(BodyPublishers.ofString(body)));
        }

        HttpResponse<String> put(String path, String body) throws IOException, InterruptedException {
            return send(request(path).PUT(BodyPublishers.ofString(body)));
        }

        HttpResponse<String> delete(String path) throws IOException, InterruptedException {
            return send(request(path).DELETE());
        }

        HttpRequest.Builder request(String path) {
            return anonymousRequest(path)
                    .header("Content-Type", "application/json")
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("X-XSRF-TOKEN", csrfToken);
        }
    }

    private User newUser() {
        User user = new User();
        jdbc.sql("insert into accounts (id, email) values (?, ?)")
                .params(user.id, user.id + "@example.com")
                .update();
        return user;
    }

    /** PostgreSQL as a tick leaves it. Ticking itself is covered by the learning tests. */
    private void addLearned(User user) {
        jdbc.sql("insert into user_skills (account_id, skill_id, level, years, source) "
                        + "values (?, 14, 'BASIC', 0, 'LEARNING')")
                .param(user.id)
                .update();
    }

    private OffsetDateTime updatedAt(User user) {
        return jdbc.sql("select updated_at from user_skills where account_id = ?")
                .param(user.id)
                .query(OffsetDateTime.class)
                .single();
    }

    private HttpRequest.Builder anonymousRequest(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), BodyHandlers.ofString());
    }

    private static Map<String, Object> object(HttpResponse<String> response) {
        return JsonMapper.shared().readValue(response.body(), new TypeReference<>() {
        });
    }

    private static void assertValidationProblem(HttpResponse<String> response, String... failingFields) {
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("content-type")).contains("application/problem+json");
        assertThat((List<?>) object(response).get("errors"))
                .<Object>extracting(error -> ((Map<?, ?>) error).get("field"))
                .containsExactly((Object[]) failingFields);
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
