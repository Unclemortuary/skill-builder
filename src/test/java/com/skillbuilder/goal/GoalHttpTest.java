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
import java.util.Base64;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared setup for tests of the goal API. Subclasses declare their own database container.
 * Every test has its own accounts, so none sees another one's data.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with its class's database container
@DirtiesContext
abstract class GoalHttpTest {

    static final String GOAL = "/api/goal";
    static final String PREVIEW = "/api/goal/preview";
    private static final byte[] KEY = randomKey();

    final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    JdbcClient jdbc;

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry registry) {
        registry.add("skillbuilder.jwt-key", () -> Base64.getEncoder().encodeToString(KEY));
    }

    /** A signed-in account. Signing in itself is covered by the account tests. */
    class User {

        final UUID id = TestAccounts.newAccount(jdbc);
        final String session = sessionJwt(id);
        private final String csrfToken = UUID.randomUUID().toString();

        HttpResponse<String> get() throws IOException, InterruptedException {
            return send(request(GOAL).GET());
        }

        HttpResponse<String> post(String body) throws IOException, InterruptedException {
            return send(request(GOAL).POST(BodyPublishers.ofString(body)));
        }

        HttpResponse<String> put(String body) throws IOException, InterruptedException {
            return send(request(GOAL).PUT(BodyPublishers.ofString(body)));
        }

        HttpResponse<String> preview(String body) throws IOException, InterruptedException {
            return send(request(PREVIEW).POST(BodyPublishers.ofString(body)));
        }

        /** With the session cookie and the CSRF token. */
        HttpRequest.Builder request(String path) {
            return anonymousRequest(path)
                    .header("Cookie", "session=" + session + "; XSRF-TOKEN=" + csrfToken)
                    .header("X-XSRF-TOKEN", csrfToken);
        }
    }

    User newUser() {
        return new User();
    }

    HttpRequest.Builder anonymousRequest(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
    }

    HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), BodyHandlers.ofString());
    }

    static JsonNode json(String text) {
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
