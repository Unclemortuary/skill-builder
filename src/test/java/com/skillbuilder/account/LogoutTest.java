package com.skillbuilder.account;

import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** DELETE /api/session */
class LogoutTest extends AccountHttpTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void clearsTheSessionCookie() {
        Browser browser = signedInBrowser(uniqueEmail());

        HttpResponse<String> response = browser.delete("/api/session");

        assertClearsTheSession(response);
        assertThat(browser.get("/api/account").statusCode()).isEqualTo(401);
    }

    @Test
    void canBeRepeated() {
        Browser browser = signedInBrowser(uniqueEmail());

        assertThat(browser.delete("/api/session").statusCode()).isEqualTo(204);
        assertThat(browser.delete("/api/session").statusCode()).isEqualTo(204);
    }

    @Test
    void succeedsForSomeoneWhoNeverLoggedIn() {
        assertThat(newBrowser().delete("/api/session").statusCode()).isEqualTo(204);
    }

    @Test
    void clearsABrokenSessionCookie() {
        Browser browser = newBrowser();
        browser.setCookie(Browser.SESSION_COOKIE, "not-a-jwt");

        assertClearsTheSession(browser.delete("/api/session"));
    }

    @Test
    void clearsAnExpiredSessionCookie() {
        Browser browser = signedInBrowser(uniqueEmail());
        CLOCK.advance(Duration.ofDays(8));

        assertClearsTheSession(browser.delete("/api/session"));
    }

    @Test
    void leavesACopyOfTheCookieValidUntilItExpires() {
        // Accepted in issue #1: the server keeps no list of logged-out tokens
        Browser browser = signedInBrowser(uniqueEmail());
        Browser thief = newBrowser();
        thief.setCookie(Browser.SESSION_COOKIE, browser.cookie(Browser.SESSION_COOKIE));

        assertThat(browser.delete("/api/session").statusCode()).isEqualTo(204);

        assertThat(thief.get("/api/account").statusCode()).isEqualTo(200);
    }

    @Test
    void allowsSigningInToTheSameAccountAgain() {
        String email = uniqueEmail();
        Browser browser = signedInBrowser(email);
        String before = browser.get("/api/account").body();
        assertThat(browser.delete("/api/session").statusCode()).isEqualTo(204);

        assertThat(requestLink(browser, email).statusCode()).isEqualTo(202);
        assertThat(signInWithToken(browser, tokenOf(lastSentLink())).statusCode()).isEqualTo(204);

        assertThat(browser.get("/api/account").body()).isEqualTo(before);
    }

    private static void assertClearsTheSession(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(Browser.setCookieHeader(response, Browser.SESSION_COOKIE)).hasValueSatisfying(cookie ->
                assertThat(cookie.split("; ")).contains("session=", "Max-Age=0", "Path=/"));
    }
}
