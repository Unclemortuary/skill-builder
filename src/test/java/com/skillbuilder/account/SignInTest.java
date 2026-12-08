package com.skillbuilder.account;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** POST /api/session, and opening the link that leads to it */
class SignInTest extends AccountHttpTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void signsInWithTheTokenFromTheLink() {
        String token = requestToken(uniqueEmail());

        HttpResponse<String> response = signInWithToken(newBrowser(), token);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        assertThat(Browser.setCookieHeader(response, Browser.SESSION_COOKIE)).isPresent();
    }

    @Test
    void signsInToTheAccountTheLinkWasSentTo() {
        String alex = uniqueEmail();
        String sam = uniqueEmail();
        String alexToken = requestToken(alex);
        requestToken(sam);
        Browser browser = newBrowser();

        signInWithToken(browser, alexToken);

        assertThat(browser.get("/api/account").body()).contains(alex).doesNotContain(sam);
    }

    @Test
    void rejectsAnUnknownToken() {
        Browser browser = browserWithCsrfToken();

        assertRejected(signInWithToken(browser, UUID.randomUUID().toString()));
    }

    @Test
    void rejectsARequestWithoutAToken() {
        Browser browser = browserWithCsrfToken();

        assertRejected(browser.post("/api/session", Map.of()));
    }

    @Test
    void rejectsATokenThatWasAlreadyUsed() {
        String token = requestToken(uniqueEmail());
        assertThat(signInWithToken(newBrowser(), token).statusCode()).isEqualTo(204);

        assertRejected(signInWithToken(newBrowser(), token));
    }

    @Test
    void acceptsATokenJustBefore15Minutes() {
        String token = requestToken(uniqueEmail());
        CLOCK.advance(Duration.ofMinutes(15).minusSeconds(1));

        assertThat(signInWithToken(newBrowser(), token).statusCode()).isEqualTo(204);
    }

    @Test
    void rejectsATokenAfter15Minutes() {
        String token = requestToken(uniqueEmail());
        CLOCK.advance(Duration.ofMinutes(15).plusSeconds(1));

        assertRejected(signInWithToken(newBrowser(), token));
    }

    @Test
    void keepsAnOlderLinkUsableAfterANewerOneIsRequested() {
        String email = uniqueEmail();
        String older = requestToken(email);
        String newer = requestToken(email);

        assertThat(signInWithToken(newBrowser(), older).statusCode()).isEqualTo(204);
        assertThat(signInWithToken(newBrowser(), newer).statusCode()).isEqualTo(204);
    }

    @Test
    void signsInOnlyOnceWhenOneLinkIsUsedTwiceAtOnce() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            String token = requestToken(uniqueEmail());
            Browser first = newBrowser();
            Browser second = newBrowser();
            first.csrfToken();
            second.csrfToken();

            List<Integer> statuses = simultaneously(
                    () -> signInWithToken(first, token).statusCode(),
                    () -> signInWithToken(second, token).statusCode());

            assertThat(statuses).containsExactlyInAnyOrder(204, 401);
        }
    }

    @Test
    void showsTheConfirmationPageWithoutUsingUpTheLink() {
        String token = requestToken(uniqueEmail());

        // The page's script signs in. Fetching the page alone, as email scanners do, must not
        HttpResponse<String> page = newBrowser().get("/login/confirm?token=" + token);

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("<div id=\"root\">");
        assertThat(Browser.setCookieHeader(page, Browser.SESSION_COOKIE)).isEmpty();
        assertThat(signInWithToken(newBrowser(), token).statusCode()).isEqualTo(204);
    }

    @Test
    void letsABrowserWithABrokenSessionCookieSignInAgain() {
        String email = uniqueEmail();
        Browser browser = newBrowser();
        browser.setCookie(Browser.SESSION_COOKIE, "not-a-jwt");

        assertThat(requestLink(browser, email).statusCode()).isEqualTo(202);
        assertThat(signInWithToken(browser, tokenOf(lastSentLink())).statusCode()).isEqualTo(204);
        assertThat(browser.get("/api/account").statusCode()).isEqualTo(200);
    }

    @Test
    void letsABrowserWithAnExpiredSessionSignInAgain() {
        String email = uniqueEmail();
        Browser browser = signedInBrowser(email);
        CLOCK.advance(Duration.ofDays(8));

        assertThat(requestLink(browser, email).statusCode()).isEqualTo(202);
        assertThat(signInWithToken(browser, tokenOf(lastSentLink())).statusCode()).isEqualTo(204);
        assertThat(browser.get("/api/account").statusCode()).isEqualTo(200);
    }

    /** Makes sure that a rejection is about the login token, not about a missing CSRF token. */
    private Browser browserWithCsrfToken() {
        Browser browser = newBrowser();
        assertThat(browser.csrfToken()).isNotNull();
        return browser;
    }

    private static void assertRejected(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(Browser.setCookieHeader(response, Browser.SESSION_COOKIE)).isEmpty();
    }
}
