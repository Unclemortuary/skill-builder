package com.skillbuilder.account;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Talks to the running app over real HTTP, keeping cookies as a browser does. It returns the
 * CSRF token the way the frontend will: read from a cookie, sent back in a header.
 */
class Browser {

    static final String SESSION_COOKIE = "session";
    static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private final HttpClient client = HttpClient.newHttpClient();
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private final String baseUrl;

    Browser(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    HttpResponse<String> get(String path) {
        return send(request(path).GET());
    }

    HttpResponse<String> post(String path, Map<String, String> form) {
        return postWithCsrfToken(path, form, csrfToken());
    }

    HttpResponse<String> delete(String path) {
        return deleteWithCsrfToken(path, csrfToken());
    }

    /** A null token leaves the CSRF header out. */
    HttpResponse<String> postWithCsrfToken(String path, Map<String, String> form, String csrfToken) {
        String body = form.entrySet().stream()
                .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), UTF_8))
                .collect(Collectors.joining("&"));
        return send(withCsrfToken(request(path), csrfToken)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(BodyPublishers.ofString(body)));
    }

    /** A null token leaves the CSRF header out. */
    HttpResponse<String> deleteWithCsrfToken(String path, String csrfToken) {
        return send(withCsrfToken(request(path), csrfToken).DELETE());
    }

    /** The current CSRF token, loading one first if the browser has none. */
    String csrfToken() {
        if (!cookies.containsKey(CSRF_COOKIE)) {
            get("/api/account");
        }
        return cookies.get(CSRF_COOKIE);
    }

    String cookie(String name) {
        return cookies.get(name);
    }

    void setCookie(String name, String value) {
        cookies.put(name, value);
    }

    void removeCookie(String name) {
        cookies.remove(name);
    }

    /** The Set-Cookie header for the named cookie, with all its attributes. */
    static Optional<String> setCookieHeader(HttpResponse<?> response, String name) {
        return response.headers().allValues("set-cookie").stream()
                .filter(header -> header.startsWith(name + "="))
                .findFirst();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path));
    }

    private static HttpRequest.Builder withCsrfToken(HttpRequest.Builder request, String csrfToken) {
        return csrfToken == null ? request : request.header(CSRF_HEADER, csrfToken);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) {
        if (!cookies.isEmpty()) {
            request.header("Cookie", cookies.entrySet().stream()
                    .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                    .collect(Collectors.joining("; ")));
        }
        try {
            HttpResponse<String> response = client.send(request.build(), BodyHandlers.ofString());
            response.headers().allValues("set-cookie").forEach(this::store);
            return response;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private void store(String setCookie) {
        String[] nameAndValue = setCookie.split(";", 2)[0].split("=", 2);
        if (nameAndValue[1].isEmpty() || setCookie.contains("Max-Age=0")) {
            cookies.remove(nameAndValue[0]);
        } else {
            cookies.put(nameAndValue[0], nameAndValue[1]);
        }
    }
}
