package com.skillbuilder.account;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.ott.GenerateOneTimeTokenRequest;
import org.springframework.security.authentication.ott.InMemoryOneTimeTokenService;
import org.springframework.security.authentication.ott.OneTimeTokenAuthenticationToken;
import org.springframework.security.authentication.ott.OneTimeTokenService;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.ott.OneTimeTokenLoginConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.util.UriComponentsBuilder;

/** One-time token login, the JWT cookie and CSRF protection. */
@Configuration
class SecurityConfig {

    private static final Duration LINK_LIFETIME = Duration.ofMinutes(15);
    private static final int MAX_EMAIL_LENGTH = 254;
    /** Something before one "@", and a domain with a dot after it. */
    private static final Pattern EMAIL_SHAPE = Pattern.compile("[^@]+@[^@]+\\.[^@]+");

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Kept in memory: a restart cancels the links that have not been used. */
    @Bean
    OneTimeTokenService oneTimeTokenService(Clock clock) {
        InMemoryOneTimeTokenService tokens = new InMemoryOneTimeTokenService();
        tokens.setClock(clock);
        return tokens;
    }

    /** Holding a valid token is the whole proof of identity, so there is nothing to look up here. */
    @Bean
    UserDetailsService userDetailsService() {
        return email -> new User(email, "", List.of());
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            OneTimeTokenService tokens,
            JwtCookie jwtCookie,
            AccountService accounts,
            LoginLinkSender sender,
            AccountProperties properties) {
        RequestMatcher api = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
        RequestMatcher signInOrOut = new OrRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher("/api/login-links"),
                PathPatternRequestMatcher.withDefaults().matcher("/api/session"));
        // Pages ignore the cookie, and so do signing in and out: a stale one must not block them
        RequestMatcher needsSession = new AndRequestMatcher(api, new NegatedRequestMatcher(signInOrOut));

        return http
                .csrf(csrf -> csrf.spa())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(needsSession).authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilter(sessionCookieFilter(jwtCookie, needsSession))
                .oneTimeTokenLogin(login -> configureLinkLogin(login, tokens, jwtCookie, accounts, sender, properties))
                .build();
    }

    /**
     * Logs a request in from the JWT cookie. Added by hand: Spring's resource server setup
     * would switch CSRF protection off for every request that carries the cookie.
     */
    private static BearerTokenAuthenticationFilter sessionCookieFilter(JwtCookie jwtCookie, RequestMatcher needsSession) {
        return new BearerTokenAuthenticationFilter(
                new ProviderManager(new JwtAuthenticationProvider(jwtCookie.decoder())),
                request -> {
                    String jwt = needsSession.matches(request) ? jwtCookie.read(request) : null;
                    return jwt == null ? null : new BearerTokenAuthenticationToken(jwt);
                });
    }

    /** Requesting a login link, and signing in with the token from it. */
    private static void configureLinkLogin(
            OneTimeTokenLoginConfigurer<HttpSecurity> login,
            OneTimeTokenService tokens,
            JwtCookie jwtCookie,
            AccountService accounts,
            LoginLinkSender sender,
            AccountProperties properties) {
        login
                // The screens are in the frontend, so Spring generates none
                .loginPage("/")
                .showDefaultSubmitPage(false)
                .tokenService(tokens)
                .tokenGeneratingUrl("/api/login-links")
                .generateRequestResolver(SecurityConfig::linkRequest)
                .tokenGenerationSuccessHandler((request, response, token) -> {
                    accounts.createIfMissing(token.getUsername());
                    sender.send(token.getUsername(), loginLink(properties, token.getTokenValue()));
                    response.setStatus(HttpServletResponse.SC_ACCEPTED);
                })
                .loginProcessingUrl("/api/session")
                // A missing token must fail like a wrong one, not be skipped
                .authenticationConverter(request -> new OneTimeTokenAuthenticationToken(
                        Objects.requireNonNullElse(request.getParameter("token"), "")))
                .successHandler((request, response, authentication) -> {
                    Account account = accounts.get(authentication.getName());
                    response.addHeader(HttpHeaders.SET_COOKIE, jwtCookie.issue(account).toString());
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                })
                .failureHandler((request, response, failure) ->
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED));
    }

    /** Null for an invalid email: the request then reaches AccountController, which answers 400. */
    private static GenerateOneTimeTokenRequest linkRequest(HttpServletRequest request) {
        String email = trimSpaces(Objects.requireNonNullElse(request.getParameter("username"), ""))
                .toLowerCase(Locale.ROOT);
        return isValidEmail(email) ? new GenerateOneTimeTokenRequest(email, LINK_LIFETIME) : null;
    }

    private static boolean isValidEmail(String email) {
        return email.length() <= MAX_EMAIL_LENGTH
                && email.chars().noneMatch(c -> isSpace(c) || Character.isISOControl(c))
                && EMAIL_SHAPE.matcher(email).matches();
    }

    private static String trimSpaces(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    /**
     * What the browser's trim() removes: tabs, line breaks, every Unicode space, including
     * the non-breaking ones that Java's strip() keeps, and U+FEFF.
     */
    private static boolean isSpace(int character) {
        return Character.isSpaceChar(character)
                || (character >= '\t' && character <= '\r')
                || character == '\uFEFF';
    }

    private static URI loginLink(AccountProperties properties, String token) {
        return UriComponentsBuilder.fromUriString(properties.appUrl())
                .path("/login/confirm")
                .queryParam("token", token)
                .build()
                .toUri();
    }
}
