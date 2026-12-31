package com.javaboard.service.google;

import com.javaboard.service.web.WholeAnswer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;

/**
 * A Google service account by its key file (JSON): signs a short JWT with the account's key and trades it for an access
 * token of one scope, kept until shortly before it runs out. The key file stays on the server; its contents and the
 * tokens are never logged.
 */
public final class GoogleServiceAccount {

    private static final Duration LIMIT = Duration.ofSeconds(10);

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String projectId;
    private final String email;
    private final PrivateKey key;
    private final URI tokenUri;
    private final String scope;
    private final Clock clock;
    private String accessToken;
    private Instant accessTokenUntil = Instant.EPOCH;

    /** Google gave no token for the key: it was deleted there, or this server's clock is wrong. */
    public static final class KeyRefused extends IOException {
        KeyRefused(int status) {
            super("the token endpoint answered HTTP " + status);
        }
    }

    /** @throws IllegalArgumentException when the file is not the key of a service account */
    public GoogleServiceAccount(Path keyFile, String scope, Clock clock) throws IOException, GeneralSecurityException {
        var file = json.readTree(Files.readString(keyFile));
        this.projectId = text(file, "project_id");
        this.email = text(file, "client_email");
        this.key = privateKey(text(file, "private_key"));
        this.tokenUri = URI.create(file.path("token_uri").asString("https://oauth2.googleapis.com/token"));
        this.scope = scope;
        this.clock = clock;
    }

    public String projectId() {
        return projectId;
    }

    /** The account's address, which others give permissions to. */
    public String email() {
        return email;
    }

    /** A current access token, fetched again five minutes before the last one runs out. */
    public synchronized String accessToken() throws IOException, InterruptedException, GeneralSecurityException {
        var now = clock.instant();
        if (accessToken != null && now.isBefore(accessTokenUntil)) {
            return accessToken;
        }
        var form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + jwt(now);
        var response = WholeAnswer.of(client, HttpRequest.newBuilder(tokenUri).timeout(LIMIT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString(), LIMIT);
        int status = response.statusCode();
        if (status == 400 || status == 401 || status == 403) {
            throw new KeyRefused(status);
        }
        if (status != 200) {
            throw new IOException("the token endpoint answered HTTP " + status);
        }
        var answer = json.readTree(response.body());
        accessToken = text(answer, "access_token");
        accessTokenUntil = now.plusSeconds(Math.max(60, answer.path("expires_in").asLong(3600) - 300));
        return accessToken;
    }

    /** The token was refused (401): the next one is fetched anew. */
    public synchronized void forgetToken() {
        accessTokenUntil = Instant.EPOCH;
    }

    private String jwt(Instant now) throws GeneralSecurityException {
        var encoder = Base64.getUrlEncoder().withoutPadding();
        var claims = new LinkedHashMap<String, Object>();
        claims.put("iss", email);
        claims.put("scope", scope);
        claims.put("aud", tokenUri.toString());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.getEpochSecond() + 3600);
        var unsigned = encoder.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8))
                + "." + encoder.encodeToString(json.writeValueAsBytes(claims));
        var signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key);
        signature.update(unsigned.getBytes(StandardCharsets.US_ASCII));
        return unsigned + "." + encoder.encodeToString(signature.sign());
    }

    private static PrivateKey privateKey(String pem) throws GeneralSecurityException {
        var base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }

    private static String text(JsonNode node, String field) {
        var value = node.path(field).asString("");
        if (value.isBlank()) {
            throw new IllegalArgumentException("the service account key has no " + field);
        }
        return value;
    }
}
