package com.skillbuilder.account;

import java.net.URI;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/**
 * Shared setup for tests of the account API. Subclasses declare their own database container.
 * Every test uses its own email address, so no test sees another one's data.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "skillbuilder.app-url=" + AccountHttpTest.APP_URL)
@Testcontainers
// Closes the application together with its class's database container
@DirtiesContext
abstract class AccountHttpTest {

    /** Deliberately not the address the tests call: links must come from configuration. */
    static final String APP_URL = "https://skills.example.test";

    static final MutableClock CLOCK = new MutableClock();

    @LocalServerPort
    private int port;

    @Autowired
    JdbcClient jdbc;

    /** Stands in for the email: records every link the app tries to send. */
    @MockitoBean
    LoginLinkSender loginLinkSender;

    @TestBean
    private Clock clock;

    static Clock clock() {
        return CLOCK;
    }

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String encoded = Base64.getEncoder().encodeToString(key);
        registry.add("skillbuilder.jwt-key", () -> encoded);
    }

    @BeforeEach
    void resetClock() {
        CLOCK.reset();
    }

    Browser newBrowser() {
        return new Browser("http://localhost:" + port);
    }

    static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    static HttpResponse<String> requestLink(Browser browser, String email) {
        return browser.post("/api/login-links", Map.of("username", email));
    }

    static HttpResponse<String> signInWithToken(Browser browser, String token) {
        return browser.post("/api/session", Map.of("token", token));
    }

    /** Requests a link and returns the token inside it. */
    String requestToken(String email) {
        assertThat(requestLink(newBrowser(), email).statusCode()).isEqualTo(202);
        return tokenOf(lastSentLink());
    }

    /** A browser that has gone through the whole sign-in flow. */
    Browser signedInBrowser(String email) {
        String token = requestToken(email);
        Browser browser = newBrowser();
        assertThat(signInWithToken(browser, token).statusCode()).isEqualTo(204);
        return browser;
    }

    URI lastSentLink() {
        ArgumentCaptor<URI> link = ArgumentCaptor.forClass(URI.class);
        verify(loginLinkSender, atLeastOnce()).send(anyString(), link.capture());
        return link.getValue();
    }

    static String tokenOf(URI loginLink) {
        assertThat(loginLink.getQuery()).startsWith("token=");
        return loginLink.getQuery().substring("token=".length());
    }

    int accountsWithEmail(String email) {
        return jdbc.sql("select count(*) from accounts where email = ?").param(email).query(Integer.class).single();
    }

    UUID accountId(String email) {
        return jdbc.sql("select id from accounts where email = ?").param(email).query(UUID.class).single();
    }

    /** Releases both calls at the same moment. */
    static <T> List<T> simultaneously(Callable<T> first, Callable<T> second) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> call : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            return List.of(futures.get(0).get(), futures.get(1).get());
        }
    }
}
