package com.skillbuilder.catalog;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/** The /api/catalog endpoints, on a database that was empty when the app started. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class CatalogApiTest {

    private static final byte[] KEY = randomKey();

    /** Copied from issue #3: id, name, and the mapped skills with their ids, in mapping order. */
    private static final String ROLES = """
            backend-developer | Back-end Developer | REST API (377), SQL (92), PostgreSQL (14), Redis (19), Docker (13), Microservices (71), JWT (1203), Git (233)
            frontend-developer | Front-end Developer | HTML (21), CSS (22), JavaScript (7), TypeScript (26), React.js (9), Tailwind (129), Vite (1159), Jest (452), Git (233)
            fullstack-developer | Full-stack Developer | HTML (21), CSS (22), TypeScript (26), React.js (9), Node.js (33), REST API (377), PostgreSQL (14), Docker (13), Git (233)
            mobile-developer | Mobile Developer | Mobile (388), React Native (41), Flutter (42), Firebase (139), REST API (377), Git (233)
            android-developer | Android Developer | Android (110), Kotlin (124), Java (56), Firebase (139), REST API (377), Git (233)
            ios-developer | iOS Developer | iOS (111), Mobile (388), Firebase (139), REST API (377), Git (233)
            devops-engineer | DevOps Engineer | DevOps (177), Linux (204), Bash (97), Docker (13), Kubernetes (88), Terraform (152), Jenkins (72), GitHub Actions (1183), GitLab (1285), Grafana (134), Git (233)
            cloud-engineer | Cloud Engineer | AWS (17), Azure (103), Google Cloud (133), Terraform (152), Kubernetes (88), Docker (13), Linux (204)
            site-reliability-engineer | Site Reliability Engineer | Linux (204), Bash (97), Kubernetes (88), Docker (13), Grafana (134), Terraform (152), Golang (52)
            data-engineer | Data Engineer | Data Engineering (179), SQL (92), Python (75), PostgreSQL (14), Pandas (173), NoSQL (505), AWS (17)
            data-scientist | Data Scientist | Python (75), NumPy (167), Pandas (173), Machine Learning (385), SQL (92)
            machine-learning-engineer | Machine Learning Engineer | Machine Learning (385), Python (75), NumPy (167), Pandas (173), Docker (13)
            ai-engineer | AI Engineer | AI Engineering (1574), OpenAI API (558), Prompt Engineering (559), LangChain (612), RAG (1319), Python (75), FastAPI (430)
            data-analyst | Data Analyst | Data Analytics (315), SQL (92), Microsoft Power BI (130), Tableau (454), Python (75), Pandas (173)
            bi-developer | BI Developer | Microsoft Power BI (130), Tableau (454), SQL (92), MSSQL (68), Data Analytics (315)
            qa-engineer | QA Engineer | QA (386), Automation Testing (414), Selenium (150), Playwright (521), Cypress (378), Postman (74), Jira (225)
            database-administrator | Database Administrator | SQL (92), PostgreSQL (14), MySQL (5), MSSQL (68), Oracle (93), Linux (204)
            system-administrator | System Administrator | Linux (204), Bash (97), MS 365 (743), Azure (103), Docker (13)
            project-manager | Project Manager | Project Management (60), Agile (231), Scrum (232), Jira (225)
            product-manager | Product Manager | Agile (231), Scrum (232), Jira (225), Figma (118), Data Analytics (315)
            ui-ux-designer | UI/UX Designer | Design (78), Figma (118), HTML (21), CSS (22)
            java-developer | Java Developer | Java (56), Spring Boot (80), SQL (92), REST API (377), Microservices (71), Git (233)
            dotnet-developer | .NET Developer | C# (91), .NET Core (156), MSSQL (68), REST API (377), Azure (103), Git (233)
            python-developer | Python Developer | Python (75), Django (57), Flask (58), FastAPI (430), SQL (92), REST API (377), Git (233)
            php-developer | PHP Developer | PHP (1), Laravel (4), MySQL (5), REST API (377), Git (233)
            wordpress-developer | WordPress Developer | WordPress (53), PHP (1), MySQL (5), HTML (21), CSS (22), JavaScript (7)
            nodejs-developer | Node.js Developer | Node.js (33), Express.js (49), Nest.js (163), TypeScript (26), MongoDB (12), REST API (377)
            go-developer | Go Developer | Golang (52), REST API (377), Microservices (71), PostgreSQL (14), Docker (13), Kubernetes (88)
            flutter-developer | Flutter Developer | Flutter (42), Dart (186), Firebase (139), Mobile (388)
            react-native-developer | React Native Developer | React Native (41), TypeScript (26), Firebase (139), Mobile (388)
            power-platform-developer | Power Platform Developer | Microsoft Power Platform (749), Microsoft Power BI (130), MS 365 (743), Azure (103)
            """;

    private static final String STACKS = """
            mern | MERN | MongoDB (12), Express.js (49), React.js (9), Node.js (33)
            mean | MEAN | MongoDB (12), Express.js (49), Angular (181), Node.js (33)
            mevn | MEVN | MongoDB (12), Express.js (49), Vue.js (10), Node.js (33)
            pern | PERN | PostgreSQL (14), Express.js (49), React.js (9), Node.js (33)
            lamp | LAMP | Linux (204), MySQL (5), PHP (1)
            t3 | T3 | Next.js (113), TypeScript (26), Tailwind (129)
            jamstack | JAMstack | JavaScript (7), REST API (377), HTML (21)
            vilt | VILT | Vue.js (10), Laravel (4), Tailwind (129)
            farm | FARM | FastAPI (430), React.js (9), MongoDB (12)
            django-react | Django + React | Django (57), PostgreSQL (14), React.js (9)
            spring-boot-react | Spring Boot + React | Spring Boot (80), PostgreSQL (14), React.js (9)
            spring-boot-angular | Spring Boot + Angular | Spring Boot (80), PostgreSQL (14), Angular (181)
            dotnet-angular | .NET + Angular | .NET Core (156), C# (91), MSSQL (68), Angular (181)
            dotnet-azure | .NET on Azure | .NET Core (156), C# (91), MSSQL (68), Azure (103), Azure DevOps (1491)
            aws-serverless | AWS Serverless | AWS Lambda (95), AWS S3 (96), Node.js (33), REST API (377)
            flutter-firebase | Flutter + Firebase | Flutter (42), Dart (186), Firebase (139)
            cloud-native | Cloud Native | Docker (13), Kubernetes (88), Microservices (71), Grafana (134), Terraform (152)
            pydata | PyData | Python (75), NumPy (167), Pandas (173)
            langchain-rag | LangChain RAG | LangChain (612), OpenAI API (558), RAG (1319)
            """;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry registry) {
        registry.add("skillbuilder.jwt-key", () -> Base64.getEncoder().encodeToString(KEY));
    }

    @Test
    void returnsEverySkillSortedByNameToALoggedInUser() throws Exception {
        HttpResponse<String> response = get("/api/catalog/skills");

        assertThat(response.statusCode()).isEqualTo(200);
        List<Map<String, Object>> skills = JsonMapper.shared().readValue(response.body(), new TypeReference<>() {
        });
        assertThat(skills).hasSize(100).allSatisfy(skill ->
                assertThat(skill).containsOnlyKeys("id", "name", "parentId"));
        assertThat(skills)
                .extracting(skill -> (String) skill.get("name"))
                .isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
        assertThat(skills).anySatisfy(skill -> assertThat(skill)
                .containsEntry("id", 113).containsEntry("name", "Next.js").containsEntry("parentId", 33));
        assertThat(skills).anySatisfy(skill -> assertThat(skill)
                .containsEntry("id", 7).containsEntry("name", "JavaScript").containsEntry("parentId", null));
    }

    @Test
    void returnsEveryRoleWithItsSkillsSortedByName() throws Exception {
        assertListsTheTable("/api/catalog/roles", ROLES, 31);
    }

    @Test
    void returnsEveryStackWithItsSkillsSortedByName() throws Exception {
        assertListsTheTable("/api/catalog/stacks", STACKS, 19);
    }

    /** The match test table of issue #3. An empty cell means that the list is empty. */
    @ParameterizedTest
    @CsvSource(textBlock = """
            Senior Android dev at Google, android-developer,
            Andriod developer,            android-developer,
            MERN,                         ,                    mern
            mern stack,                   ,                    mern
            Android dev using MERN,       android-developer,   mern
            Full stack developer,         fullstack-developer,
            devops,                       devops-engineer,
            Spring Boot and Angular,      ,                    spring-boot-angular
            I want to bake bread,         ,
            """)
    void putsTheExpectedRoleAndStackFirst(String text, String role, String stack) throws Exception {
        Map<String, List<String>> ids = matchedIds(text);

        assertThat(ids.get("roles").stream().findFirst().orElse(null)).isEqualTo(role);
        assertThat(ids.get("stacks").stream().findFirst().orElse(null)).isEqualTo(stack);
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            'ANDROID-DEVELOPER!!',     android-developer
            fullstack developer,       fullstack-developer
            front end developer,       frontend-developer
            Back-End,                  backend-developer
            nodejs developer,          nodejs-developer
            'ui / ux designer',        ui-ux-designer
            Pyhton developer,          python-developer
            devpos,                    devops-engineer
            Andriod,                   android-developer
            ReactNative developer,     react-native-developer
            """)
    void ignoresCasePunctuationAndSmallTypos(String text, String role) throws Exception {
        assertThat(matchedIds(text).get("roles")).first().isEqualTo(role);
    }

    @Test
    void findsANameWrittenWithoutItsSpace() throws Exception {
        assertThat(matchedIds("Springboot and Angular").get("stacks")).first().isEqualTo("spring-boot-angular");
    }

    @ParameterizedTest
    @ValueSource(strings = {"data", "data science"})
    void returnsEveryRoleThatTheTextCouldMean(String text) throws Exception {
        assertThat(matchedIds(text).get("roles"))
                .containsExactly("data-analyst", "data-engineer", "data-scientist");
    }

    @Test
    void returnsTheThreeBestMatchesWithEqualOnesOrderedByName() throws Exception {
        assertThat(matchedIds("python, java, iOS or android developer").get("roles"))
                .containsExactly("android-developer", "ios-developer", "java-developer");
    }

    @Test
    void putsAFullMatchBeforeAPartialOne() throws Exception {
        assertThat(matchedIds("Spring Boot with React").get("stacks"))
                .containsExactly("spring-boot-react", "spring-boot-angular");
    }

    @ParameterizedTest
    @ValueSource(strings = {"developer", "senior engineer", "manager", "I could not say"})
    void matchesNothingOnWordsThatDoNotTellRolesApart(String text) throws Exception {
        assertThat(matchedIds(text)).isEqualTo(Map.of("roles", List.of(), "stacks", List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"React developer", "React.js developer"})
    void doesNotSuggestAMobileRoleToAReactDeveloper(String text) throws Exception {
        assertThat(matchedIds(text).get("roles")).isEmpty();
    }

    @Test
    void doesNotCountAConnectingWordOfAName() throws Exception {
        assertThat(matchedIds("I want to work on Azure").get("stacks")).isEmpty();
    }

    @Test
    void doesNotTakeProtectForProjectWhenTheTextIsAboutData() throws Exception {
        assertThat(matchedIds("I want to protect my data").get("roles")).doesNotContain("project-manager");
    }

    @Test
    void returnsMatchesInTheSameShapeAsTheLists() throws Exception {
        Map<String, List<Map<String, Object>>> matches = JsonMapper.shared()
                .readValue(get("/api/catalog/matches?q=MERN").body(), new TypeReference<>() {
                });

        assertThat(matches).containsOnlyKeys("roles", "stacks");
        assertThat(matches.get("stacks")).containsExactly(
                Map.of("id", "mern", "name", "MERN", "skillIds", List.of(12, 49, 9, 33)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?q=", "?q=%20%20%20"})
    void refusesAMissingOrBlankText(String query) throws Exception {
        assertBadTextProblem(get("/api/catalog/matches" + query));
    }

    @Test
    void acceptsATextOfUpTo500Characters() throws Exception {
        assertThat(get("/api/catalog/matches?q=" + "a".repeat(500)).statusCode()).isEqualTo(200);
        assertBadTextProblem(get("/api/catalog/matches?q=" + "a".repeat(501)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/catalog/skills",
            "/api/catalog/roles",
            "/api/catalog/stacks",
            "/api/catalog/matches?q=MERN"})
    void answers401WhenNotLoggedIn(String path) throws Exception {
        assertThat(send(request(path)).statusCode()).isEqualTo(401);
    }

    private void assertListsTheTable(String path, String table, int size) throws Exception {
        Map<Integer, String> skillNames = JsonMapper.shared()
                .readValue(get("/api/catalog/skills").body(), new TypeReference<List<Skill>>() {
                })
                .stream()
                .collect(Collectors.toMap(Skill::id, Skill::name));
        List<Map<String, Object>> expected = table.lines()
                .map(line -> line.split(" \\| "))
                .sorted(Comparator.comparing((String[] cells) -> cells[1], String.CASE_INSENSITIVE_ORDER))
                .map(cells -> Map.of("id", cells[0], "name", cells[1], "skillIds", skillIds(cells[2], skillNames)))
                .toList();

        HttpResponse<String> response = get(path);

        assertThat(response.statusCode()).isEqualTo(200);
        List<Map<String, Object>> entries = JsonMapper.shared().readValue(response.body(), new TypeReference<>() {
        });
        assertThat(entries).hasSize(size).containsExactlyElementsOf(expected);
    }

    /** The ids of "SQL (92), Git (233)", checking that each id belongs to the skill named before it. */
    private static List<Integer> skillIds(String cell, Map<Integer, String> skillNames) {
        return Arrays.stream(cell.split(", "))
                .map(skill -> {
                    int open = skill.lastIndexOf(" (");
                    int id = Integer.parseInt(skill.substring(open + 2, skill.length() - 1));
                    assertThat(skillNames).containsEntry(id, skill.substring(0, open));
                    return id;
                })
                .toList();
    }

    /** The ids in each list of the answer to this text. */
    private Map<String, List<String>> matchedIds(String text) throws Exception {
        HttpResponse<String> response = get("/api/catalog/matches?q=" + URLEncoder.encode(text, UTF_8));

        assertThat(response.statusCode()).isEqualTo(200);
        Map<String, List<Map<String, Object>>> matches = JsonMapper.shared()
                .readValue(response.body(), new TypeReference<>() {
                });
        return matches.entrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey,
                list -> list.getValue().stream().map(entry -> (String) entry.get("id")).toList()));
    }

    private static void assertBadTextProblem(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("content-type")).contains("application/problem+json");
        Map<String, Object> problem = JsonMapper.shared().readValue(response.body(), new TypeReference<>() {
        });
        assertThat((String) problem.get("detail")).contains("'q'");
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return send(request(path).header("Cookie", "session=" + sessionJwt()));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.build(), BodyHandlers.ofString());
        }
    }

    /** What signing in puts in the session cookie. Signing in itself is covered by the account tests. */
    private static String sessionJwt() {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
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
