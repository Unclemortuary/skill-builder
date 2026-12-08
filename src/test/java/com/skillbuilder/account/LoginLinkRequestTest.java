package com.skillbuilder.account;

import java.net.URI;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.authentication.ott.OneTimeTokenService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** POST /api/login-links */
class LoginLinkRequestTest extends AccountHttpTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    /** Tokens live in memory, so this is how to see whether one was saved. */
    @MockitoSpyBean
    private OneTimeTokenService tokenService;

    @Test
    void createsTheAccountAndSendsALinkForANewEmail() {
        String email = uniqueEmail();

        HttpResponse<String> response = requestLink(newBrowser(), email);

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(accountsWithEmail(email)).isOne();
        ArgumentCaptor<URI> link = ArgumentCaptor.forClass(URI.class);
        verify(loginLinkSender).send(eq(email), link.capture());
        assertThat(link.getValue().toString()).startsWith(APP_URL + "/login/confirm?token=");
        assertThat(tokenOf(link.getValue())).isNotBlank();
    }

    @Test
    void keepsTheSameAccountAndSendsAFreshLinkForAKnownEmail() {
        String email = uniqueEmail();
        String firstToken = requestToken(email);
        UUID firstId = accountId(email);

        String secondToken = requestToken(email);

        assertThat(secondToken).isNotEqualTo(firstToken);
        assertThat(accountsWithEmail(email)).isOne();
        assertThat(accountId(email)).isEqualTo(firstId);
        verify(loginLinkSender, times(2)).send(eq(email), any());
    }

    @Test
    void answersNewAndKnownEmailsTheSameWay() {
        String email = uniqueEmail();

        HttpResponse<String> whenNew = requestLink(newBrowser(), email);
        HttpResponse<String> whenKnown = requestLink(newBrowser(), email);

        assertThat(whenNew.statusCode()).isEqualTo(202);
        assertThat(whenKnown.statusCode()).isEqualTo(202);
        assertThat(whenKnown.body()).isEqualTo(whenNew.body());
    }

    @Test
    void storesAndSendsToTheTrimmedLowercasedEmail() {
        String email = uniqueEmail();

        HttpResponse<String> response = requestLink(newBrowser(), "  " + email.toUpperCase() + "  ");

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(accountsWithEmail(email)).isOne();
        verify(loginLinkSender).send(eq(email), any());
    }

    /** The spaces a browser trims, but Java's own trimming leaves in place. */
    @ParameterizedTest
    @ValueSource(strings = {"\u00a0", "\u2007", "\u202f", "\ufeff"})
    void trimsEveryKindOfSurroundingSpace(String space) {
        String email = uniqueEmail();

        HttpResponse<String> response = requestLink(newBrowser(), space + email + space);

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(accountsWithEmail(email)).isOne();
        verify(loginLinkSender).send(eq(email), any());
    }

    @Test
    void treatsEmailsThatDifferOnlyInCaseAsOneAccount() {
        String email = uniqueEmail();

        assertThat(requestLink(newBrowser(), "A-" + email).statusCode()).isEqualTo(202);
        assertThat(requestLink(newBrowser(), "a-" + email).statusCode()).isEqualTo(202);

        assertThat(jdbc.sql("select count(*) from accounts where lower(email) = ?")
                .param("a-" + email)
                .query(Integer.class)
                .single())
                .isOne();
    }

    static List<String> invalidEmails() {
        // 255 characters, one more than an email address can have. Each part is within its own limit.
        String tooLong = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(58) + ".com";
        return List.of(
                "",
                "   ",
                "plainaddress",
                "@example.com",
                "alex@",
                "alex@example",
                "alex@@example.com",
                "alex smith@example.com",
                tooLong,
                // Spaces that look like any other: non-breaking, narrow non-breaking, zero-width
                "alex\u00a0smith@example.com",
                "alex@exam\u202fple.com",
                "alex\ufeffsmith@example.com",
                // Control characters. The database cannot store the first one at all
                "alex\0@example.com",
                "alex@example.com\0",
                "alex\u007fsmith@example.com");
    }

    @ParameterizedTest
    @MethodSource("invalidEmails")
    void rejectsAnInvalidEmailWithAMessageAndSavesNothing(String email) {
        assertRejected(Map.of("username", email));
    }

    @Test
    void rejectsARequestWithoutTheEmailField() {
        assertRejected(Map.of());
    }

    @Test
    void acceptsALongButValidEmailAllTheWayThroughSignIn() {
        String email = uniqueEmail().replace("@", "@" + "b".repeat(60) + ".");

        Browser browser = signedInBrowser(email);

        assertThat(browser.get("/api/account").body()).contains(email);
    }

    @Test
    void keepsOneAccountWhenTwoFirstRequestsArriveAtOnce() throws Exception {
        // A race does not happen on every attempt, so try several new emails
        for (int attempt = 0; attempt < 20; attempt++) {
            String email = uniqueEmail();
            Browser first = newBrowser();
            Browser second = newBrowser();
            first.csrfToken();
            second.csrfToken();

            List<Integer> statuses = simultaneously(
                    () -> requestLink(first, email).statusCode(),
                    () -> requestLink(second, email).statusCode());

            assertThat(statuses).containsExactly(202, 202);
            assertThat(accountsWithEmail(email)).isOne();
        }
    }

    private void assertRejected(Map<String, String> form) {
        Browser browser = newBrowser();
        browser.csrfToken();
        int accounts = accountCount();

        HttpResponse<String> response = browser.post("/api/login-links", form);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("content-type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/problem+json"));
        JsonNode problem = JsonMapper.shared().readTree(response.body());
        assertThat(problem.path("detail").asString("")).containsIgnoringCase("email");
        assertThat(accountCount()).isEqualTo(accounts);
        verify(tokenService, never()).generate(any());
        verify(loginLinkSender, never()).send(anyString(), any());
    }

    private int accountCount() {
        return jdbc.sql("select count(*) from accounts").query(Integer.class).single();
    }
}
