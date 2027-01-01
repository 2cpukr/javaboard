package com.javaboard.support;

import tools.jackson.databind.json.JsonMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stand-in for the four SNS providers in tests, on a local port: authorization, token, user info and key set
 * endpoints (and where the site ends a connection) at {@code /<provider>/...}, answering in each provider's own format (Naver's {@code response} wrapper,
 * Kakao's {@code kakao_account}, ID tokens for Google and Apple signed with a test RSA key). The token endpoint checks
 * the client credentials, and for Apple verifies the ES256 client secret JWT against the test key it handed out.
 * Tests say who signs in next with {@link #nextUser}; {@link #register} points the app's settings here. One server
 * serves the whole test run ({@link #shared}); tests use distinct provider user ids.
 * <p>
 * The dev-only {@code bootRunFakeSns} task starts an {@link #interactive} one instead: with nobody queued, its
 * authorization page asks who signs in (id, email, nickname), so the SNS buttons can be tried in a browser without
 * real keys. It lives in the test fixtures and is never packaged into the application.
 */
public final class FakeSocialServer {

    public static final List<String> PROVIDERS = List.of("naver", "kakao", "google", "apple");
    public static final String CLIENT_SECRET = "test-client-secret";
    /** Kakao's app admin key, sent with its disconnect notices. */
    public static final String KAKAO_ADMIN_KEY = "test-kakao-admin-key";
    /** Much longer than the site waits in tests ({@code SocialWebTest.TIMEOUT}). */
    public static final Duration HANG = Duration.ofSeconds(20);
    private static final String APPLE_TEAM = "TEAMID1234";
    private static final String APPLE_KEY_ID = "KEYID12345";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Who signs in at a provider; {@code null} values are left out of the provider's answer. */
    public record User(String id, String email, String nickname) {
    }

    private record Grant(String provider, String nonce, User user) {
    }

    private final HttpServer server;
    private final RSAKey idTokenKey;
    private final ECKey appleKey;
    private final Path appleKeyFile;
    private final Map<String, User> nextUsers = new ConcurrentHashMap<>();
    private final Map<String, String> nextErrors = new ConcurrentHashMap<>();
    private final Map<String, String> nextHangs = new ConcurrentHashMap<>();
    private final Map<String, Grant> codes = new ConcurrentHashMap<>();
    private final Map<String, Grant> accessTokens = new ConcurrentHashMap<>();
    /** Apple's refresh tokens and whose they are. */
    private final Map<String, String> refreshTokens = new ConcurrentHashMap<>();
    private final Set<String> unlinked = ConcurrentHashMap.newKeySet();
    private final Map<String, Map<String, String>> lastAuthorizations = new ConcurrentHashMap<>();
    private final boolean interactive;
    private volatile boolean appleSecretVerified;

    private static FakeSocialServer shared;

    /** The server of this test run, started on first use (any free port); it stops with the test JVM. */
    public static synchronized FakeSocialServer shared() {
        if (shared == null) {
            shared = new FakeSocialServer(0, false);
        }
        return shared;
    }

    /** A server for a person at a browser, on {@code port} of 127.0.0.1, asking who signs in (dev only). */
    public static FakeSocialServer interactive(int port) {
        return new FakeSocialServer(port, true);
    }

    private FakeSocialServer(int port, boolean interactive) {
        this.interactive = interactive;
        try {
            idTokenKey = new RSAKeyGenerator(2048).keyID("test-rsa").generate();
            appleKey = new ECKeyGenerator(Curve.P_256).keyID(APPLE_KEY_ID).generate();
            appleKeyFile = Files.createTempFile("apple-test-key", ".p8");
            appleKeyFile.toFile().deleteOnExit();
            var pkcs8 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                    .encodeToString(appleKey.toECPrivateKey().getEncoded());
            Files.writeString(appleKeyFile, "-----BEGIN PRIVATE KEY-----\n" + pkcs8 + "\n-----END PRIVATE KEY-----\n");
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/", this::handle);
        // Daemon threads, so the server never keeps the test JVM alive.
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(runnable -> {
            var thread = new Thread(runnable, "fake-social-server");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** The app settings that point every provider at this server. */
    public Map<String, String> properties() {
        var properties = new LinkedHashMap<String, String>();
        for (var provider : PROVIDERS) {
            var prefix = "javaboard.oauth." + provider + ".";
            var base = baseUrl() + "/" + provider;
            properties.put(prefix + "client-id", provider + "-client");
            properties.put(prefix + "authorization-uri", base + "/authorize");
            properties.put(prefix + "token-uri", base + "/token");
            if (provider.equals("apple")) {
                properties.put(prefix + "team-id", APPLE_TEAM);
                properties.put(prefix + "key-id", APPLE_KEY_ID);
                properties.put(prefix + "private-key-path", appleKeyFile.toString());
            } else {
                properties.put(prefix + "client-secret", CLIENT_SECRET);
                properties.put(prefix + "user-info-uri", base + "/userinfo");
            }
            if (provider.equals("kakao") || provider.equals("apple")) {
                properties.put(prefix + "unlink-uri", base + "/unlink");
            }
            if (provider.equals("kakao")) {
                properties.put(prefix + "admin-key", KAKAO_ADMIN_KEY);
            }
            if (provider.equals("google") || provider.equals("apple")) {
                properties.put(prefix + "jwk-set-uri", base + "/jwks");
                properties.put(prefix + "issuer-uri", base);
            }
        }
        return properties;
    }

    /** Points the app's settings at this server in a Spring test. */
    public void register(DynamicPropertyRegistry registry) {
        properties().forEach((name, value) -> registry.add(name, () -> value));
    }

    public void nextUser(String provider, User user) {
        nextErrors.remove(provider);
        nextUsers.put(provider, user);
    }

    /** The next sign-in at the provider ends with this OAuth error (e.g. access_denied when the user cancels). */
    public void nextError(String provider, String error) {
        nextErrors.put(provider, error);
    }

    /** The provider's next call to {@code address} ({@code token} or {@code userinfo}) gets no answer for {@link #HANG}. */
    public void nextHang(String provider, String address) {
        nextHangs.put(provider, address);
    }

    /** The query parameters of the provider's last authorization request. */
    public Map<String, String> lastAuthorization(String provider) {
        return lastAuthorizations.getOrDefault(provider, Map.of());
    }

    /** Whether Apple's token endpoint received a client secret signed with the test key, with the right claims. */
    public boolean appleSecretVerified() {
        return appleSecretVerified;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            var parts = exchange.getRequestURI().getPath().split("/");
            if (parts.length != 3) {
                send(exchange, 404, "text/plain", "not found");
                return;
            }
            var provider = parts[1];
            if (nextHangs.remove(provider, parts[2])) {
                Thread.sleep(HANG);
                return;
            }
            switch (parts[2]) {
                case "authorize" -> authorize(exchange, provider);
                case "token" -> token(exchange, provider);
                case "userinfo" -> userInfo(exchange, provider);
                case "unlink" -> unlink(exchange, provider);
                case "jwks" -> send(exchange, 200, "application/json", new JWKSet(idTokenKey.toPublicJWK()).toString());
                default -> send(exchange, 404, "text/plain", "not found");
            }
        } catch (Exception e) {
            send(exchange, 500, "text/plain", e.toString());
        }
    }

    /**
     * Answers like the provider after the person agreed: a redirect back with a code, or (Apple, form_post) the
     * fields the provider's page would post back, as JSON for the test to post itself.
     */
    private void authorize(HttpExchange exchange, String provider) throws IOException {
        if (interactive && "POST".equals(exchange.getRequestMethod())) {
            var form = parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            var user = new User(blankToNull(form.get("id")), blankToNull(form.get("email")), blankToNull(form.get("nickname")));
            answer(exchange, provider, form, user.id() == null ? null : user);
            return;
        }
        var query = parse(exchange.getRequestURI().getRawQuery());
        lastAuthorizations.put(provider, query);
        if (interactive && !nextUsers.containsKey(provider) && !nextErrors.containsKey(provider)) {
            send(exchange, 200, "text/html; charset=utf-8", InteractivePage.signIn(provider, query));
            return;
        }
        answer(exchange, provider, query, nextUsers.get(provider));
    }

    /** Sends the browser back to the app with a code for {@code user} (or the queued error, or access_denied). */
    private void answer(HttpExchange exchange, String provider, Map<String, String> request, User user) throws IOException {
        var answer = new LinkedHashMap<String, String>();
        var error = nextErrors.remove(provider);
        if (error == null && user == null && interactive) {
            error = "access_denied";
        }
        if (error != null) {
            answer.put("error", error);
        } else {
            var code = UUID.randomUUID().toString();
            codes.put(code, new Grant(provider, request.get("nonce"), user));
            answer.put("code", code);
        }
        answer.put("state", request.get("state"));
        if ("form_post".equals(request.get("response_mode"))) {
            if (interactive) {
                send(exchange, 200, "text/html; charset=utf-8", InteractivePage.formPost(request.get("redirect_uri"), answer));
                return;
            }
            answer.put("redirect_uri", request.get("redirect_uri"));
            send(exchange, 200, "application/json", JSON.writeValueAsString(answer));
            return;
        }
        var location = new StringBuilder(request.get("redirect_uri"));
        char separator = '?';
        for (var entry : answer.entrySet()) {
            location.append(separator).append(entry.getKey()).append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
            separator = '&';
        }
        exchange.getResponseHeaders().add("Location", location.toString());
        exchange.sendResponseHeaders(302, -1);
    }

    private void token(HttpExchange exchange, String provider) throws Exception {
        var form = parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        var grant = codes.remove(form.getOrDefault("code", ""));
        if (grant == null || !grant.provider().equals(provider) || !(provider + "-client").equals(form.get("client_id"))
                || !validSecret(provider, form.get("client_secret"))) {
            send(exchange, 400, "application/json", "{\"error\":\"invalid_grant\"}");
            return;
        }
        var accessToken = UUID.randomUUID().toString();
        accessTokens.put(accessToken, grant);
        var answer = new LinkedHashMap<String, Object>();
        answer.put("access_token", accessToken);
        answer.put("token_type", "Bearer");
        answer.put("expires_in", 3600);
        if (provider.equals("google") || provider.equals("apple")) {
            answer.put("id_token", idToken(provider, grant));
        }
        if (provider.equals("apple")) {
            var refreshToken = "r." + UUID.randomUUID();
            refreshTokens.put(refreshToken, grant.user().id());
            answer.put("refresh_token", refreshToken);
        }
        send(exchange, 200, "application/json", JSON.writeValueAsString(answer));
    }

    /**
     * The site ends a person's connection: Kakao's 연결 해제 with the admin key, Apple's token revocation. Kakao answers
     * 400 for somebody not connected, Apple 200 for any token.
     */
    private void unlink(HttpExchange exchange, String provider) throws Exception {
        var form = parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        boolean kakao = provider.equals("kakao");
        if (kakao ? !("KakaoAK " + KAKAO_ADMIN_KEY).equals(exchange.getRequestHeaders().getFirst("Authorization"))
                || !"user_id".equals(form.get("target_id_type"))
                : !"apple-client".equals(form.get("client_id")) || !validSecret(provider, form.get("client_secret"))) {
            send(exchange, 401, "application/json", "{\"error\":\"invalid_client\"}");
            return;
        }
        var user = kakao ? form.get("target_id") : refreshTokens.get(form.getOrDefault("token", ""));
        boolean first = user != null && unlinked.add(provider + ":" + user);
        if (kakao && !first) {
            send(exchange, 400, "application/json", "{\"msg\":\"NotRegisteredUserException\",\"code\":-101}");
            return;
        }
        send(exchange, 200, "application/json", kakao ? "{\"id\":1}" : "");
    }

    /** Whether the site ended this person's connection at Kakao or Apple. */
    public boolean unlinked(String provider, String userId) {
        return unlinked.contains(provider + ":" + userId);
    }

    /** What Apple posts when {@code userId} ended the connection there ({@code type} as Apple names it). */
    public String appleNotice(String type, String userId, Instant at) throws Exception {
        return appleNotice(baseUrl() + "/apple", idTokenKey, type, userId, at);
    }

    /** {@link #appleNotice(String, String, Instant)} signed with a key that is not Apple's. */
    public String forgedAppleNotice(String userId) throws Exception {
        return appleNotice(baseUrl() + "/apple", new RSAKeyGenerator(2048).keyID(idTokenKey.getKeyID()).generate(),
                "consent-revoked", userId, Instant.now());
    }

    private static String appleNotice(String issuer, RSAKey key, String type, String userId, Instant at) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer(issuer).audience("com.example.app").issueTime(Date.from(at))
                .jwtID(UUID.randomUUID().toString())
                .claim("events", Map.of("type", type, "sub", userId, "event_time", at.getEpochSecond()));
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return JSON.writeValueAsString(Map.of("payload", jwt.serialize()));
    }

    private boolean validSecret(String provider, String secret) throws Exception {
        if (!provider.equals("apple")) {
            return CLIENT_SECRET.equals(secret);
        }
        var jwt = SignedJWT.parse(secret);
        var claims = jwt.getJWTClaimsSet();
        boolean valid = jwt.getHeader().getAlgorithm().equals(JWSAlgorithm.ES256)
                && APPLE_KEY_ID.equals(jwt.getHeader().getKeyID())
                && jwt.verify(new ECDSAVerifier(appleKey.toECPublicKey()))
                && APPLE_TEAM.equals(claims.getIssuer())
                && "apple-client".equals(claims.getSubject())
                && claims.getAudience().contains(baseUrl() + "/apple")
                && claims.getExpirationTime().toInstant().isAfter(Instant.now());
        appleSecretVerified |= valid;
        return valid;
    }

    private String idToken(String provider, Grant grant) throws Exception {
        var user = grant.user();
        var now = Instant.now();
        var claims = new JWTClaimsSet.Builder()
                .issuer(baseUrl() + "/" + provider)
                .subject(user.id())
                .audience(provider + "-client")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(600)))
                .claim("nonce", grant.nonce());
        if (user.email() != null) {
            claims.claim("email", user.email()).claim("email_verified", provider.equals("apple") ? "true" : true);
        }
        if (user.nickname() != null && provider.equals("google")) {
            claims.claim("name", user.nickname());
        }
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(idTokenKey.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(idTokenKey));
        return jwt.serialize();
    }

    private void userInfo(HttpExchange exchange, String provider) throws IOException {
        var authorization = exchange.getRequestHeaders().getFirst("Authorization");
        var grant = authorization == null ? null : accessTokens.get(authorization.replaceFirst("^Bearer ", ""));
        if (grant == null) {
            send(exchange, 401, "application/json", "{\"error\":\"invalid_token\"}");
            return;
        }
        var user = grant.user();
        Map<String, Object> answer = switch (provider) {
            case "naver" -> {
                var response = withoutNulls("id", user.id(), "email", user.email(), "nickname", user.nickname());
                yield Map.of("resultcode", "00", "message", "success", "response", response);
            }
            case "kakao" -> {
                var account = new LinkedHashMap<String, Object>(withoutNulls("email", user.email()));
                if (user.email() != null) {
                    account.put("is_email_valid", true);
                    account.put("is_email_verified", true);
                }
                if (user.nickname() != null) {
                    account.put("profile", Map.of("nickname", user.nickname()));
                }
                yield Map.of("id", Long.parseLong(user.id()), "kakao_account", account);
            }
            default -> withoutNulls("sub", user.id(), "email", user.email(), "name", user.nickname());
        };
        send(exchange, 200, "application/json", JSON.writeValueAsString(answer));
    }

    private static Map<String, Object> withoutNulls(String... namesAndValues) {
        var map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            if (namesAndValues[i + 1] != null) {
                map.put(namesAndValues[i], namesAndValues[i + 1]);
            }
        }
        return map;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static Map<String, String> parse(String encoded) {
        var values = new LinkedHashMap<String, String>();
        if (encoded == null || encoded.isEmpty()) {
            return values;
        }
        for (var pair : encoded.split("&")) {
            var at = pair.indexOf('=');
            var name = URLDecoder.decode(at < 0 ? pair : pair.substring(0, at), StandardCharsets.UTF_8);
            values.put(name, at < 0 ? "" : URLDecoder.decode(pair.substring(at + 1), StandardCharsets.UTF_8));
        }
        return values;
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
