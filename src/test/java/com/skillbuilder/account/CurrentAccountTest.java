package com.skillbuilder.account;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** GET /api/account, and the session cookie that it reads */
class CurrentAccountTest extends AccountHttpTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void returnsTheIdAndEmailOfTheSignedInUser() {
        String email = uniqueEmail();
        Browser browser = signedInBrowser(email);

        HttpResponse<String> response = browser.get("/api/account");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(JsonMapper.shared().readValue(response.body(), Map.class))
                .isEqualTo(Map.of("id", accountId(email).toString(), "email", email));
    }

    @Test
    void answers401WithoutARedirectWhenNotLoggedIn() {
        Browser browser = signedInBrowser(uniqueEmail());
        browser.removeCookie(Browser.SESSION_COOKIE);

        HttpResponse<String> response = browser.get("/api/account");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("location")).isEmpty();
    }

    @Test
    void protectsTheSessionCookieAndKeepsItFor7Days() {
        String token = requestToken(uniqueEmail());

        HttpResponse<String> response = signInWithToken(newBrowser(), token);

        assertThat(Browser.setCookieHeader(response, Browser.SESSION_COOKIE)).hasValueSatisfying(cookie ->
                assertThat(cookie.split("; "))
                        .contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/", "Max-Age=604800"));
    }

    @Test
    void putsAJwtThatExpiresAfter7DaysInTheCookie() {
        Browser browser = signedInBrowser(uniqueEmail());

        String[] parts = browser.cookie(Browser.SESSION_COOKIE).split("\\.");

        assertThat(parts).hasSize(3);
        JsonNode claims = JsonMapper.shared().readTree(Base64.getUrlDecoder().decode(parts[1]));
        assertThat(claims.path("exp").asLong() - claims.path("iat").asLong())
                .isEqualTo(Duration.ofDays(7).toSeconds());
    }

    @Test
    void needsNothingButTheSessionCookie() {
        Browser signedIn = signedInBrowser(uniqueEmail());
        Browser other = newBrowser();
        other.setCookie(Browser.SESSION_COOKIE, signedIn.cookie(Browser.SESSION_COOKIE));

        assertThat(other.get("/api/account").statusCode()).isEqualTo(200);
    }

    @Test
    void keepsTheUserLoggedInJustBefore7Days() {
        Browser browser = signedInBrowser(uniqueEmail());
        CLOCK.advance(Duration.ofDays(7).minusMinutes(1));

        assertThat(browser.get("/api/account").statusCode()).isEqualTo(200);
    }

    @Test
    void logsTheUserOutAfter7Days() {
        Browser browser = signedInBrowser(uniqueEmail());
        // A little past the limit: token checks allow for 60 seconds of clock difference
        CLOCK.advance(Duration.ofDays(7).plusMinutes(2));

        assertThat(browser.get("/api/account").statusCode()).isEqualTo(401);
    }

    @Test
    void doesNotExtendTheSessionWhenItIsUsed() {
        Browser browser = signedInBrowser(uniqueEmail());
        CLOCK.advance(Duration.ofDays(6));

        HttpResponse<String> onDaySix = browser.get("/api/account");
        CLOCK.advance(Duration.ofDays(1).plusMinutes(2));

        assertThat(onDaySix.statusCode()).isEqualTo(200);
        assertThat(Browser.setCookieHeader(onDaySix, Browser.SESSION_COOKIE)).isEmpty();
        assertThat(browser.get("/api/account").statusCode()).isEqualTo(401);
    }

    @Test
    void rejectsACookieThatWasTamperedWith() {
        Browser alex = signedInBrowser(uniqueEmail());
        Browser sam = signedInBrowser(uniqueEmail());
        String[] alexJwt = alex.cookie(Browser.SESSION_COOKIE).split("\\.");
        String[] samJwt = sam.cookie(Browser.SESSION_COOKIE).split("\\.");

        // Sam's content under Alex's signature
        sam.setCookie(Browser.SESSION_COOKIE, String.join(".", alexJwt[0], samJwt[1], alexJwt[2]));

        assertThat(sam.get("/api/account").statusCode()).isEqualTo(401);
    }
}
