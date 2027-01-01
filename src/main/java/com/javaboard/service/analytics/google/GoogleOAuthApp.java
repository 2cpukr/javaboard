package com.javaboard.service.analytics.google;

import com.javaboard.service.web.WholeAnswer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * This site as Google knows it (an OAuth client, {@code JAVABOARD_GA_CLIENT_ID} and {@code _SECRET}): where to send an
 * administrator to allow reading Analytics, and trading what Google sends back for tokens. Codes, tokens and Google's own
 * words are never logged.
 */
@Component
public class GoogleOAuthApp {

    static final String SCOPE = "https://www.googleapis.com/auth/analytics.readonly";
    private static final Duration LIMIT = Duration.ofSeconds(10);
    private static final int MAX_BYTES = 64 * 1024;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final String id;
    private final String secret;
    private final String signInUrl;
    private final String tokenBase;

    /** What an administrator allowed: {@code email} is empty when Google did not tell it. */
    record Grant(String refreshToken, String email, boolean readsAnalytics) {
    }

    record Access(String token, Instant until) {
    }

    /** Google did not take the code or the token: it was taken back there, expired, or is not this client's. */
    static final class Refused extends IOException {
        Refused(int status) {
            super("the token endpoint answered HTTP " + status);
        }
    }

    /** {@code signInUrl} and {@code tokenBase}: other addresses only in tests. */
    public GoogleOAuthApp(@Value("${javaboard.analytics.google.client-id:}") String id,
                          @Value("${javaboard.analytics.google.client-secret:}") String secret,
                          @Value("${javaboard.analytics.google.sign-in-url:https://accounts.google.com/o/oauth2/v2/auth}") String signInUrl,
                          @Value("${javaboard.analytics.google.token-base:https://oauth2.googleapis.com}") String tokenBase) {
        this.id = id == null ? "" : id.strip();
        this.secret = secret == null ? "" : secret.strip();
        this.signInUrl = signInUrl;
        this.tokenBase = tokenBase;
    }

    /** Whether the client is set on this server. */
    public boolean registered() {
        return !id.isEmpty() && !secret.isEmpty();
    }

    String id() {
        return id;
    }

    byte[] secret() {
        return secret.getBytes(StandardCharsets.UTF_8);
    }

    /** Google's sign-in and consent, coming back to {@code callback}; always asked, as only then a refresh token comes. */
    String consentUrl(String callback, String state) {
        return UriComponentsBuilder.fromUriString(signInUrl)
                .queryParam("client_id", "{id}").queryParam("redirect_uri", "{callback}").queryParam("response_type", "code")
                .queryParam("scope", "{scope}").queryParam("state", "{state}")
                .queryParam("access_type", "offline").queryParam("prompt", "{prompt}")
                .encode().buildAndExpand(Map.of("id", id, "callback", callback, "scope", "openid email " + SCOPE,
                        "state", state, "prompt", "consent select_account")).toUriString();
    }

    Grant grant(String code, String callback) throws IOException, InterruptedException {
        var answer = token(Map.of("grant_type", "authorization_code", "code", code, "redirect_uri", callback,
                "client_id", id, "client_secret", secret));
        return new Grant(text(answer, "refresh_token"), email(answer.path("id_token").asString("")),
                Arrays.asList(answer.path("scope").asString("").split(" ")).contains(SCOPE));
    }

    /** A new access token, to be used until five minutes before it runs out. */
    Access access(String refreshToken) throws IOException, InterruptedException {
        var now = Instant.now();
        var answer = token(Map.of("grant_type", "refresh_token", "refresh_token", refreshToken, "client_id", id, "client_secret", secret));
        return new Access(text(answer, "access_token"), now.plusSeconds(Math.max(60, answer.path("expires_in").asLong(3600) - 300)));
    }

    /** Takes back at Google what was allowed; one that Google no longer knows is as good as taken back. */
    void revoke(String refreshToken) throws IOException, InterruptedException {
        var status = post("/revoke", Map.of("token", refreshToken)).statusCode();
        if (status != 200 && status != 400) {
            throw new IOException("the revoke endpoint answered HTTP " + status);
        }
    }

    private JsonNode token(Map<String, String> form) throws IOException, InterruptedException {
        var response = post("/token", form);
        int status = response.statusCode();
        if (status == 400 || status == 401 || status == 403) {
            throw new Refused(status);
        }
        if (status != 200) {
            throw new IOException("the token endpoint answered HTTP " + status);
        }
        return read(response.body());
    }

    private HttpResponse<String> post(String path, Map<String, String> form) throws IOException, InterruptedException {
        var body = form.entrySet().stream().map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return WholeAnswer.of(client, HttpRequest.newBuilder(URI.create(tokenBase + path)).timeout(LIMIT)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES), LIMIT);
    }

    /** The address in an ID token that came straight from Google over HTTPS, so its signature needs no check. */
    private String email(String idToken) throws IOException {
        var parts = idToken.split("\\.");
        if (parts.length != 3) {
            return "";
        }
        try {
            return read(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)).path("email").asString("");
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private JsonNode read(String body) throws IOException {
        try {
            return json.readTree(body);
        } catch (JacksonException e) {
            throw new IOException("not JSON"); // Without the cause: it may quote a token.
        }
    }

    private static String text(JsonNode node, String field) throws IOException {
        var value = node.path(field).asString("");
        if (value.isBlank()) {
            throw new IOException("no " + field + " in the answer");
        }
        return value;
    }
}
