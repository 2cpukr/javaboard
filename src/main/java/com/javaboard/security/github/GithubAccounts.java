package com.javaboard.security.github;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;

/**
 * Asks GitHub which account an administrator signed in with (an OAuth app, authorization code): the address to send
 * the browser to, then from the code GitHub sends back the account's number, name and whether it has GitHub's own
 * two-factor sign-in on (scope {@code read:user}). The token is used for that one question and given back at once
 * (revoked), never stored or logged. The OAuth app's id and secret come from the environment
 * ({@code JAVABOARD_ADMIN_GITHUB_CLIENT_ID}, {@code _CLIENT_SECRET}); without them the GitHub step is not offered.
 */
@Component
public class GithubAccounts {

    /** A GitHub account: {@code twoFactor} is GitHub's own two-factor sign-in. */
    public record Account(long id, String login, boolean twoFactor) {
    }

    private static final Logger log = LoggerFactory.getLogger(GithubAccounts.class);

    private final String clientId;
    private final String clientSecret;
    private final String webUrl;
    private final String apiUrl;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    public GithubAccounts(@Value("${javaboard.admin.github.client-id:}") String clientId,
                          @Value("${javaboard.admin.github.client-secret:}") String clientSecret,
                          @Value("${javaboard.admin.github.web-url:https://github.com}") String webUrl,
                          @Value("${javaboard.admin.github.api-url:https://api.github.com}") String apiUrl) {
        this.clientId = clientId == null ? "" : clientId.strip();
        this.clientSecret = clientSecret == null ? "" : clientSecret.strip();
        this.webUrl = trim(webUrl);
        this.apiUrl = trim(apiUrl);
    }

    /** Whether the OAuth app is set on this server. */
    public boolean available() {
        return !clientId.isEmpty() && !clientSecret.isEmpty();
    }

    /**
     * Where to send the browser: GitHub's sign-in and approval, coming back to {@code callback} with {@code state}.
     * {@code chooseAccount} lets the administrator pick another signed-in GitHub account (linking).
     */
    public String authorizeUrl(String callback, String state, boolean chooseAccount) {
        var url = UriComponentsBuilder.fromUriString(webUrl + "/login/oauth/authorize")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", callback)
                .queryParam("scope", "read:user")
                .queryParam("state", state)
                .queryParam("allow_signup", "false");
        if (chooseAccount) {
            url.queryParam("prompt", "select_account");
        }
        return url.encode().build().toUriString();
    }

    /** The account that approved {@code code}; empty when GitHub refused or could not be reached. */
    public Optional<Account> account(String code, String callback) {
        if (!available() || code == null || code.isBlank()) {
            return Optional.empty();
        }
        String token = null;
        try {
            var form = "client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret) + "&code=" + enc(code)
                    + "&redirect_uri=" + enc(callback);
            var answer = client.send(HttpRequest.newBuilder(URI.create(webUrl + "/login/oauth/access_token"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
            token = json.readTree(answer.body()).path("access_token").asString("");
            if (answer.statusCode() != 200 || token.isEmpty()) {
                log.warn("GitHub did not give a token (HTTP {})", answer.statusCode());
                return Optional.empty();
            }
            var user = client.send(HttpRequest.newBuilder(URI.create(apiUrl + "/user"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer " + token)
                    .GET().build(), HttpResponse.BodyHandlers.ofString());
            if (user.statusCode() != 200) {
                log.warn("GitHub did not tell the account (HTTP {})", user.statusCode());
                return Optional.empty();
            }
            var body = json.readTree(user.body());
            long id = body.path("id").asLong(0);
            if (id <= 0) {
                return Optional.empty();
            }
            return Optional.of(new Account(id, body.path("login").asString(""),
                    body.path("two_factor_authentication").asBoolean(false)));
        } catch (IOException | RuntimeException e) {
            log.warn("GitHub could not be asked: {}", e.getClass().getSimpleName());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } finally {
            if (token != null && !token.isEmpty()) {
                revoke(token);
            }
        }
    }

    /** Gives the token back: it was needed for one question only. */
    private void revoke(String token) {
        try {
            var basic = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
            client.send(HttpRequest.newBuilder(URI.create(apiUrl + "/applications/" + clientId + "/token"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Basic " + basic)
                    .header("Content-Type", "application/json")
                    .method("DELETE", HttpRequest.BodyPublishers.ofString(json.writeValueAsString(
                            java.util.Map.of("access_token", token)))).build(), HttpResponse.BodyHandlers.discarding());
        } catch (IOException | RuntimeException e) {
            log.warn("GitHub token not given back: {}", e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String trim(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
