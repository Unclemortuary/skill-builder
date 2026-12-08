package com.skillbuilder.profile;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import com.skillbuilder.llm.FakeAnthropic;
import com.skillbuilder.llm.FakeAnthropic.Reply;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The daily limit on turns, for all accounts together. It has a test class of its own for its own database. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext
class ProfileChatDailyLimitTest {

    private static final byte[] KEY = randomKey();
    private static final FakeAnthropic ANTHROPIC = new FakeAnthropic();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("skillbuilder.jwt-key", () -> Base64.getEncoder().encodeToString(KEY));
        registry.add("skillbuilder.llm.api-key", () -> "test-key");
        registry.add("skillbuilder.llm.base-url", ANTHROPIC::baseUrl);
        registry.add("skillbuilder.profile-agent.daily-turn-limit", () -> 2);
    }

    /** The limit is shared by all accounts, so every test starts with a day nobody has used. */
    @BeforeEach
    void startWithAnUnusedDay() {
        jdbc.sql("delete from onboarding_chats").update();
        ANTHROPIC.forget();
    }

    @AfterAll
    static void stopFake() {
        ANTHROPIC.close();
    }

    @Test
    void turnsOfAllAccountsTogetherUseUpTheDay() throws Exception {
        ANTHROPIC.answerWith(request -> Reply.toolUse("ask_question", Map.of("text", "Which?")));

        assertThat(send(newAccount()).statusCode()).isEqualTo(200);
        assertThat(send(newAccount()).statusCode()).isEqualTo(200);
        UUID third = newAccount();
        HttpResponse<String> refused = send(third);

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(JsonMapper.shared().readTree(refused.body()).path("reason").asString())
                .isEqualTo("DAILY_LIMIT_REACHED");
        assertThat(refused.headers().firstValue("content-type").orElse("")).contains("application/problem+json");
        // Nothing of the refused message is stored, and the agent was not called for it
        assertThat(jdbc.sql("select count(*) from onboarding_messages where account_id = ?")
                .param(third).query(Integer.class).single()).isZero();
        assertThat(ANTHROPIC.requests()).hasSize(2);
    }

    @Test
    void aChatThatHasStartedIsFinishedWhenTheDayIsUsedUp() throws Exception {
        ANTHROPIC.answerWith(request -> Reply.toolUse("ask_question", Map.of("text", "Which?")));
        UUID started = newAccount();
        assertThat(send(started).statusCode()).isEqualTo(200);
        assertThat(send(newAccount()).statusCode()).isEqualTo(200);

        assertThat(send(started).statusCode()).isEqualTo(429);

        assertThat(jdbc.sql("select status from onboarding_chats where account_id = ?")
                .param(started).query(String.class).single()).isEqualTo("FAILED");
        assertThat(send(started).statusCode()).isEqualTo(409);
    }

    @Test
    void turnsOfEarlierDaysDoNotCount() throws Exception {
        UUID old = newAccount();
        jdbc.sql("insert into onboarding_chats (account_id, status) values (?, 'DONE')").param(old).update();
        jdbc.sql("insert into onboarding_messages (account_id, role, text, created_at) "
                + "values (?, 'USER', 'old', now() - interval '2 days')").param(old).update();
        jdbc.sql("insert into onboarding_messages (account_id, role, text, created_at) "
                + "values (?, 'USER', 'old', now() - interval '2 days')").param(old).update();
        ANTHROPIC.answerWith(request -> Reply.toolUse("ask_question", Map.of("text", "Which?")));

        assertThat(send(newAccount()).statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> send(UUID account) throws Exception {
        String boundary = "----test";
        String body = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"text\"\r\n\r\nJava.\r\n--"
                + boundary + "--\r\n";
        String csrf = UUID.randomUUID().toString();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/profile/chat"))
                .header("Cookie", "session=" + sessionJwt(account) + "; XSRF-TOKEN=" + csrf)
                .header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(BodyPublishers.ofString(body))
                .build();
        return client.send(request, BodyHandlers.ofString());
    }

    private UUID newAccount() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into accounts (id, email) values (?, ?)").params(id, id + "@example.com").update();
        return id;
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
