package com.skillbuilder.account;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Every POST and DELETE needs the CSRF token, otherwise 403 and nothing happens. */
class CsrfTest extends AccountHttpTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void givesTheFrontendATokenItCanRead() {
        HttpResponse<String> response = newBrowser().get("/api/account");

        assertThat(Browser.setCookieHeader(response, Browser.CSRF_COOKIE))
                .hasValueSatisfying(cookie -> assertThat(cookie).doesNotContain("HttpOnly"));
    }

    @Test
    void refusesALinkRequestWithoutTheToken() {
        String email = uniqueEmail();
        Browser browser = newBrowser();
        browser.csrfToken();

        HttpResponse<String> response =
                browser.postWithCsrfToken("/api/login-links", Map.of("username", email), null);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(accountsWithEmail(email)).isZero();
        verify(loginLinkSender, never()).send(eq(email), any());
        assertThat(requestLink(browser, email).statusCode()).isEqualTo(202);
    }

    @Test
    void refusesASignInWithoutTheTokenAndLeavesTheLinkUsable() {
        String token = requestToken(uniqueEmail());
        Browser browser = newBrowser();
        browser.csrfToken();

        HttpResponse<String> response = browser.postWithCsrfToken("/api/session", Map.of("token", token), null);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(Browser.setCookieHeader(response, Browser.SESSION_COOKIE)).isEmpty();
        assertThat(signInWithToken(browser, token).statusCode()).isEqualTo(204);
    }

    @Test
    void refusesALogoutWithoutTheTokenAndKeepsTheUserLoggedIn() {
        Browser browser = signedInBrowser(uniqueEmail());

        HttpResponse<String> response = browser.deleteWithCsrfToken("/api/session", null);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(browser.get("/api/account").statusCode()).isEqualTo(200);
        assertThat(browser.delete("/api/session").statusCode()).isEqualTo(204);
    }

    @Test
    void stillRequiresTheTokenFromALoggedInUserRequestingALink() {
        // The session cookie must never exempt a request from the CSRF check
        Browser browser = signedInBrowser(uniqueEmail());
        String other = uniqueEmail();

        HttpResponse<String> response =
                browser.postWithCsrfToken("/api/login-links", Map.of("username", other), null);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(accountsWithEmail(other)).isZero();
    }

    @Test
    void refusesAWrongTokenOnEveryPostAndDelete() {
        Browser browser = signedInBrowser(uniqueEmail());
        browser.csrfToken();
        String wrong = UUID.randomUUID().toString();

        assertThat(browser.postWithCsrfToken("/api/login-links", Map.of("username", uniqueEmail()), wrong)
                .statusCode()).isEqualTo(403);
        assertThat(browser.postWithCsrfToken("/api/session", Map.of("token", wrong), wrong)
                .statusCode()).isEqualTo(403);
        assertThat(browser.deleteWithCsrfToken("/api/session", wrong)
                .statusCode()).isEqualTo(403);
    }
}
