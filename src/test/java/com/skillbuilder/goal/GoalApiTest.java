package com.skillbuilder.goal;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** GET, POST and PUT /api/goal. Every test has its own accounts, so none sees another one's goal. */
class GoalApiTest extends GoalHttpTest {

    /** Next.js with its parents Node.js and JavaScript. */
    private static final String NEXT_JS = goal("null", "[]", "[]", "[7, 33, 113]");
    /** The Java Developer role, keeping only Java of its skills. */
    private static final String JAVA = goal("\"Learn Java\"", "[\"java-developer\"]", "[]", "[56]");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void answers404BeforeAnyGoalIsSaved() throws Exception {
        User user = newUser();

        assertThat(user.get().statusCode()).isEqualTo(404);
        assertThat(user.put(NEXT_JS).statusCode()).isEqualTo(404);
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @Test
    void createsAGoalAndReturnsItWithNamesAndWhatNeedsEachSkill() throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.post(
                goal("\"  I want to build web apps  \"", "[\"nodejs-developer\"]", "[\"t3\"]", "[7, 33, 113]"));

        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode created = json(response.body());
        assertThat(created.propertyNames())
                .containsExactlyInAnyOrder("summary", "roles", "stacks", "skills", "createdAt", "updatedAt");
        assertThat(created.get("summary").stringValue()).isEqualTo("I want to build web apps");
        assertThat(created.get("roles"))
                .isEqualTo(json("[{\"id\": \"nodejs-developer\", \"name\": \"Node.js Developer\"}]"));
        assertThat(created.get("stacks")).isEqualTo(json("[{\"id\": \"t3\", \"name\": \"T3\"}]"));
        assertThat(created.get("skills")).isEqualTo(json("""
                [
                    {"skillId": 7, "name": "JavaScript", "parentId": null, "mandatoryFor": [33, 113]},
                    {"skillId": 33, "name": "Node.js", "parentId": 7, "mandatoryFor": [113]},
                    {"skillId": 113, "name": "Next.js", "parentId": 33, "mandatoryFor": []}
                ]
                """));
        assertThat(instant(created, "createdAt")).isEqualTo(instant(created, "updatedAt"));
        HttpResponse<String> read = user.get();
        assertThat(read.statusCode()).isEqualTo(200);
        assertThat(json(read.body())).isEqualTo(created);
    }

    @Test
    void doesNotAddBackASkillRemovedFromARole() throws Exception {
        User user = newUser();

        // The Node.js Developer role without MongoDB (12)
        user.post(goal("null", "[\"nodejs-developer\"]", "[]", "[221, 7, 505, 33, 377, 26, 49, 163]"));

        JsonNode saved = json(user.get().body());
        assertThat(saved.get("roles")).hasSize(1);
        assertThat(skillIds(saved)).containsExactlyInAnyOrder(221, 7, 505, 33, 377, 26, 49, 163);
    }

    /** As after a catalog change that gives a skill of a saved goal a parent the goal does not have. */
    @Test
    void returnsAParentThatTheSavedGoalLacks() throws Exception {
        User user = newUser();
        user.post(NEXT_JS);
        jdbc.sql("delete from goal_skills where account_id = ? and skill_id = 7").param(user.id).update();

        assertThat(skillIds(json(user.get().body()))).containsExactly(7, 33, 113);
    }

    @Test
    void storesARepeatedIdOnce() throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.post(goal("null",
                "[\"nodejs-developer\", \"nodejs-developer\"]", "[\"t3\", \"t3\"]", "[7, 33, 26, 7, 33]"));

        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode saved = json(user.get().body());
        assertThat(saved.get("roles")).hasSize(1);
        assertThat(saved.get("stacks")).hasSize(1);
        assertThat(skillIds(saved)).containsExactly(7, 33, 26);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"roleIds\": [], \"stackIds\": [], \"skillIds\": [7]}",
            "{\"summary\": null, \"roleIds\": [], \"stackIds\": [], \"skillIds\": [7]}",
            "{\"summary\": \"\", \"roleIds\": [], \"stackIds\": [], \"skillIds\": [7]}",
            "{\"summary\": \"  \\n  \", \"roleIds\": [], \"stackIds\": [], \"skillIds\": [7]}"})
    void returnsAMissingOrBlankSummaryAsNull(String body) throws Exception {
        User user = newUser();

        assertThat(user.post(body).statusCode()).isEqualTo(201);

        assertThat(json(user.get().body()).get("summary").isNull()).isTrue();
    }

    @Test
    void acceptsASummaryOf2000Characters() throws Exception {
        String summary = "\"" + "a".repeat(2000) + "\"";

        assertThat(newUser().post(goal(summary, "[]", "[]", "[7]")).statusCode()).isEqualTo(201);
    }

    @Test
    void refusesASummaryOver2000Characters() throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.post(goal("\"" + "a".repeat(2001) + "\"", "[]", "[]", "[7]"));

        assertFailingFields(response, "summary");
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"roleIds": [], "stackIds": [], "skillIds": []}                     | skillIds
            {"roleIds": ["java-developer"], "stackIds": [], "skillIds": []}     | skillIds roleIds
            {"summary": 5, "roleIds": [], "stackIds": [], "skillIds": []}       | summary skillIds
            {"roleIds": ["astronaut"], "stackIds": [], "skillIds": []}          | roleIds skillIds
            {"roleIds": [], "stackIds": "t3", "skillIds": []}                   | stackIds skillIds
            {"roleIds": ["astronaut"], "stackIds": ["t3"], "skillIds": [33]}    | roleIds
            {}                                                                  | roleIds stackIds skillIds
            {"roleIds": [], "stackIds": [], "skillIds": ["7"]}                  | skillIds
            {"summary": 5, "roleIds": [], "stackIds": [], "skillIds": [7]}      | summary
            """)
    void namesTheFieldsThatAreNotValidAndSavesNothing(String body, String failingFields) throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.post(body);

        assertFailingFields(response, failingFields.split(" "));
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @Test
    void listsAWrongFieldTogetherWithEveryRuleTheGoalBreaks() throws Exception {
        User user = newUser();
        String tooLong = "\"" + "a".repeat(2001) + "\"";

        HttpResponse<String> response =
                user.post(goal(tooLong, "[\"java-developer\"]", "[\"t3\"]", "[33]"));

        assertFailingFields(response, "summary", "roleIds", "stackIds", "skillIds");
        assertThat(json(response.body()).get("rolesWithoutSkills")).isEqualTo(json("[\"java-developer\"]"));
        assertThat(json(response.body()).get("stacksWithoutSkills")).isEqualTo(json("[\"t3\"]"));
        assertThat(json(response.body()).get("missingParents"))
                .isEqualTo(json("[{\"skillId\": 7, \"requiredBy\": [33]}]"));
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @Test
    void listsTheUnknownIdsAndSavesNothing() throws Exception {
        User user = newUser();

        HttpResponse<String> response =
                user.post(goal("null", "[\"astronaut\"]", "[\"nope\"]", "[7, 99999]"));

        assertFailingFields(response, "roleIds", "stackIds", "skillIds");
        assertThat(json(response.body()).get("errors").values())
                .extracting(error -> error.get("message").stringValue())
                .containsExactly("Unknown ids: astronaut.", "Unknown ids: nope.", "Unknown ids: 99999.");
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            [33]       | [{"skillId": 7, "requiredBy": [33]}]
            [113]      | [{"skillId": 7, "requiredBy": [113]}, {"skillId": 33, "requiredBy": [113]}]
            [7, 113]   | [{"skillId": 33, "requiredBy": [113]}]
            [113, 33]  | [{"skillId": 7, "requiredBy": [33, 113]}]
            """)
    void refusesASkillWithoutItsAncestorsAndSaysWhichAreMissing(String skillIds, String missingParents)
            throws Exception {
        User user = newUser();

        HttpResponse<String> response = user.post(goal("null", "[]", "[]", skillIds));

        assertFailingFields(response, "skillIds");
        assertThat(json(response.body()).get("errors").get(0).get("message").stringValue())
                .isEqualTo("mandatory skill removal not allowed");
        assertThat(json(response.body()).get("missingParents")).isEqualTo(json(missingParents));
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @Test
    void refusesARoleOrStackWithNoneOfItsSkillsLeft() throws Exception {
        User user = newUser();

        // JavaScript is only a parent of the skills mapped to either of them
        HttpResponse<String> response = user.post(
                goal("null", "[\"java-developer\", \"nodejs-developer\"]", "[\"t3\"]", "[7, 33]"));

        assertFailingFields(response, "roleIds", "stackIds");
        assertThat(json(response.body()).get("rolesWithoutSkills")).isEqualTo(json("[\"java-developer\"]"));
        assertThat(json(response.body()).get("stacksWithoutSkills")).isEqualTo(json("[\"t3\"]"));
        assertThat(user.get().statusCode()).isEqualTo(404);
    }

    @Test
    void refusesASecondGoalAndKeepsTheFirst() throws Exception {
        User user = newUser();
        String first = user.post(NEXT_JS).body();

        HttpResponse<String> response = user.post(JAVA);

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(json(user.get().body())).isEqualTo(json(first));
    }

    @Test
    void replacesTheWholeGoal() throws Exception {
        User user = newUser();
        JsonNode first = json(user.post(
                goal("\"Web\"", "[\"nodejs-developer\"]", "[\"t3\"]", "[7, 33, 113]")).body());

        HttpResponse<String> response = user.put(JAVA);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode changed = json(response.body());
        assertThat(changed.get("summary").stringValue()).isEqualTo("Learn Java");
        assertThat(changed.get("roles").values())
                .extracting(role -> role.get("id").stringValue())
                .containsExactly("java-developer");
        assertThat(changed.get("stacks")).isEmpty();
        assertThat(skillIds(changed)).containsExactly(56);
        assertThat(instant(changed, "createdAt")).isEqualTo(instant(first, "createdAt"));
        assertThat(instant(changed, "updatedAt")).isAfter(instant(first, "updatedAt"));
        assertThat(json(user.get().body())).isEqualTo(changed);
    }

    @Test
    void keepsTheSavedGoalWhenAChangeIsRefused() throws Exception {
        User user = newUser();
        String saved = user.post(NEXT_JS).body();

        assertThat(user.put(goal("\"Changed\"", "[]", "[]", "[113]")).statusCode()).isEqualTo(400);

        assertThat(json(user.get().body())).isEqualTo(json(saved));
    }

    @Test
    void keepsOneOfTwoGoalsCreatedAtOnce() throws Exception {
        User user = newUser();

        List<HttpResponse<String>> responses = atOnce(user.request(GOAL).POST(BodyPublishers.ofString(NEXT_JS)),
                user.request(GOAL).POST(BodyPublishers.ofString(JAVA)));

        assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
        HttpResponse<String> winner =
                responses.stream().filter(response -> response.statusCode() == 201).findFirst().orElseThrow();
        assertThat(json(user.get().body())).isEqualTo(json(winner.body()));
    }

    @RepeatedTest(5)
    void storesOneWholeRequestOfTwoChangesAtOnce() throws Exception {
        User user = newUser();
        user.post(goal("null", "[]", "[]", "[21]"));
        String web = goal("\"Web\"", "[\"nodejs-developer\"]", "[\"t3\"]", "[7, 33, 113]");

        List<HttpResponse<String>> responses = atOnce(user.request(GOAL).PUT(BodyPublishers.ofString(web)),
                user.request(GOAL).PUT(BodyPublishers.ofString(JAVA)));

        assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(200, 200);
        assertThat(withoutTimes(user.get().body()))
                .isIn(withoutTimes(responses.get(0).body()), withoutTimes(responses.get(1).body()));
    }

    @Test
    void hidesTheGoalOfAnotherUser() throws Exception {
        User owner = newUser();
        String saved = owner.post(NEXT_JS).body();
        User other = newUser();

        assertThat(other.get().statusCode()).isEqualTo(404);
        assertThat(other.put(JAVA).statusCode()).isEqualTo(404);
        assertThat(other.post(JAVA).statusCode()).isEqualTo(201);

        assertThat(json(owner.get().body())).isEqualTo(json(saved));
        assertThat(skillIds(json(other.get().body()))).containsExactly(56);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT"})
    void answers401WithoutASession(String method) throws Exception {
        String csrfToken = UUID.randomUUID().toString();

        HttpResponse<String> response = send(anonymousRequest(GOAL)
                .header("Cookie", "XSRF-TOKEN=" + csrfToken)
                .header("X-XSRF-TOKEN", csrfToken)
                .method(method, BodyPublishers.ofString(NEXT_JS)));

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void answers403WithoutTheCsrfTokenAndChangesNothing(String method) throws Exception {
        User user = newUser();
        String saved = user.post(NEXT_JS).body();

        HttpResponse<String> response = send(anonymousRequest(GOAL)
                .header("Cookie", "session=" + user.session)
                .method(method, BodyPublishers.ofString(JAVA)));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(json(user.get().body())).isEqualTo(json(saved));
    }

    /** @param summary a JSON value, as are the lists */
    private static String goal(String summary, String roleIds, String stackIds, String skillIds) {
        return "{\"summary\": %s, \"roleIds\": %s, \"stackIds\": %s, \"skillIds\": %s}"
                .formatted(summary, roleIds, stackIds, skillIds);
    }

    private List<HttpResponse<String>> atOnce(HttpRequest.Builder first, HttpRequest.Builder second)
            throws Exception {
        CompletableFuture<HttpResponse<String>> one = client.sendAsync(first.build(), BodyHandlers.ofString());
        CompletableFuture<HttpResponse<String>> two = client.sendAsync(second.build(), BodyHandlers.ofString());
        return List.of(one.get(), two.get());
    }

    /** A goal without its timestamps. */
    private static List<JsonNode> withoutTimes(String body) {
        JsonNode goal = json(body);
        return List.of(goal.get("summary"), goal.get("roles"), goal.get("stacks"), goal.get("skills"));
    }

    private static Instant instant(JsonNode goal, String field) {
        return Instant.parse(goal.get(field).stringValue());
    }

    private static List<Integer> skillIds(JsonNode goal) {
        return goal.get("skills").values().stream()
                .map(skill -> skill.get("skillId").intValue())
                .toList();
    }

    private static void assertFailingFields(HttpResponse<String> response, String... fields) {
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("content-type")).contains("application/problem+json");
        assertThat(json(response.body()).get("errors").values())
                .extracting(error -> error.get("field").stringValue())
                .containsExactly(fields);
    }
}
