package com.skillbuilder.catalog;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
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

import static org.assertj.core.api.Assertions.assertThat;

/** GET /api/catalog/skills, on a database that was empty when the app started. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
// Closes the application together with the database container
@DirtiesContext
class CatalogApiTest {

    private static final byte[] KEY = randomKey();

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
        HttpResponse<String> response = send(request().header("Cookie", "session=" + sessionJwt()));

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
    void answers401WhenNotLoggedIn() throws Exception {
        assertThat(send(request()).statusCode()).isEqualTo(401);
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/catalog/skills"));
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
