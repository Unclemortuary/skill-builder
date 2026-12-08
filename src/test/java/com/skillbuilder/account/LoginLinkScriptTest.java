package com.skillbuilder.account;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * scripts/login-link.sh run for real against the app with the "local" profile,
 * which is how a developer gets a login link without any email.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("local")
@DirtiesContext
class LoginLinkScriptTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @TempDir
    static Path linkFolder;

    @LocalServerPort
    private int port;

    private record ScriptRun(int exitCode, String output, String errors) {
    }

    @DynamicPropertySource
    static void localSettings(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String encoded = Base64.getEncoder().encodeToString(key);
        registry.add("skillbuilder.jwt-key", () -> encoded);
        registry.add("skillbuilder.login-link-file", () -> linkFile().toString());
    }

    @Test
    void printsALinkThatSignsInAsThatEmail() throws Exception {
        String email = uniqueEmail();

        ScriptRun run = runScript(appUrl(), email);

        assertSignsInAs(run, email);
    }

    @Test
    void acceptsTheEmailInAnyCaseAndWithSpaces() throws Exception {
        String email = uniqueEmail();

        ScriptRun run = runScript(appUrl(), "  " + email.toUpperCase() + " ");

        assertSignsInAs(run, email);
    }

    static Stream<Arguments> addressesTheShellNormalisesDifferently() {
        return Stream.of(
                // The shell's plain "C" locale lowercases only A to Z
                arguments("C", "J\u00d6RG", "j\u00f6rg", ""),
                // A Greek capital sigma at the end of a word has its own small letter, which the shell misses
                arguments("en_US.UTF-8", "\u039d\u0399\u039a\u039f\u03a3", "\u03bd\u03b9\u03ba\u03bf\u03c2", ""),
                // The "C" locale does not count a non-breaking space as a space
                arguments("C", "alex", "alex", "\u00a0"));
    }

    /** The script must lead to the account the app derives from the address, not one of its own. */
    @ParameterizedTest
    @MethodSource("addressesTheShellNormalisesDifferently")
    void leavesTrimmingAndLowercasingToTheApp(String locale, String typedName, String storedName, String typedAfter)
            throws Exception {
        String domain = "@" + UUID.randomUUID() + ".example.com";
        ProcessBuilder script = script(appUrl(), typedName + domain + typedAfter);
        script.environment().put("LC_ALL", locale);

        ScriptRun run = run(script);

        Browser browser = new Browser(appUrl());
        assertThat(browser.post("/api/session", Map.of("token", token(run))).statusCode()).isEqualTo(204);
        assertThat(JsonMapper.shared().readTree(browser.get("/api/account").body()).path("email").asString(""))
                .isEqualTo(storedName + domain);
    }

    @Test
    void explainsAnInvalidEmail() throws Exception {
        ScriptRun run = runScript(appUrl(), "plainaddress");

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.output()).isBlank();
        assertThat(run.errors()).containsIgnoringCase("email");
    }

    @Test
    void explainsThatTheAppCannotBeReached() throws Exception {
        ScriptRun run = runScript("http://localhost:1", uniqueEmail());

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.output()).isBlank();
        assertThat(run.errors()).contains("http://localhost:1");
    }

    @Test
    void showsUsageWhenNoEmailIsGiven() throws Exception {
        ScriptRun run = runScript(appUrl());

        assertThat(run.exitCode()).isNotZero();
        assertThat(run.errors()).contains("Usage:");
    }

    @Test
    void setsACookieThatWorksOverPlainHttpLocally() throws Exception {
        String token = token(runScript(appUrl(), uniqueEmail()));

        HttpResponse<String> response = new Browser(appUrl()).post("/api/session", Map.of("token", token));

        assertThat(Browser.setCookieHeader(response, Browser.SESSION_COOKIE)).hasValueSatisfying(cookie ->
                assertThat(cookie.split("; ")).contains("HttpOnly").doesNotContain("Secure"));
    }

    private void assertSignsInAs(ScriptRun run, String email) {
        Browser browser = new Browser(appUrl());
        assertThat(browser.post("/api/session", Map.of("token", token(run))).statusCode()).isEqualTo(204);
        assertThat(browser.get("/api/account").body()).contains(email);
    }

    /** The script prints the link and nothing else, pointing at the default local address. */
    private static String token(ScriptRun run) {
        assertThat(run.exitCode()).as(run.errors()).isZero();
        String link = run.output().strip();
        assertThat(link).startsWith("http://localhost:8080/login/confirm?token=").doesNotContain("\n");
        return URI.create(link).getQuery().substring("token=".length());
    }

    private String appUrl() {
        return "http://localhost:" + port;
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private static Path linkFile() {
        return linkFolder.resolve("login-links.log");
    }

    private static ScriptRun runScript(String appUrl, String... arguments) throws IOException, InterruptedException {
        return run(script(appUrl, arguments));
    }

    private static ProcessBuilder script(String appUrl, String... arguments) {
        ProcessBuilder builder = new ProcessBuilder("bash", "scripts/login-link.sh");
        for (String argument : arguments) {
            builder.command().add(argument);
        }
        builder.environment().put("APP_URL", appUrl);
        builder.environment().put("LOGIN_LINK_FILE", linkFile().toString());
        return builder;
    }

    private static ScriptRun run(ProcessBuilder script) throws IOException, InterruptedException {
        Process process = script.start();
        // The script prints a few lines at most, so neither pipe can fill up and block it
        assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();
        return new ScriptRun(
                process.exitValue(),
                new String(process.getInputStream().readAllBytes(), UTF_8),
                new String(process.getErrorStream().readAllBytes(), UTF_8));
    }
}
