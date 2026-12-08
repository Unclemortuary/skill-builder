package com.skillbuilder.account;

import java.time.Duration;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** The pages and their files are public, whatever the session cookie holds. */
class PagesTest extends AccountHttpTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void loadForABrowserWithABrokenSessionCookie() {
        // The same happens to a good session after JWT_KEY changes
        Browser browser = newBrowser();
        browser.setCookie(Browser.SESSION_COOKIE, "not-a-jwt");

        assertEverythingLoads(browser);
    }

    @Test
    void loadForABrowserWithAnExpiredSession() {
        Browser browser = signedInBrowser(uniqueEmail());
        CLOCK.advance(Duration.ofDays(8));

        assertEverythingLoads(browser);
    }

    private void assertEverythingLoads(Browser browser) {
        // The names of the script and style files change with each build, so read them from the page
        List<String> files = Pattern.compile("(?:src|href)=\"(/assets/[^\"]+)\"")
                .matcher(newBrowser().get("/").body())
                .results()
                .map((MatchResult match) -> match.group(1))
                .toList();
        assertThat(files).anyMatch(file -> file.endsWith(".js")).anyMatch(file -> file.endsWith(".css"));

        List<String> paths = Stream.concat(
                Stream.of("/", "/index.html", "/skills", "/goal", "/learning", "/login/confirm?token=any"),
                files.stream()).toList();

        assertThat(paths).allSatisfy(path ->
                assertThat(browser.get(path).statusCode()).as(path).isEqualTo(200));
    }
}
