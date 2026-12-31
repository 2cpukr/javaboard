package com.javaboard.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stands in for Google on 127.0.0.1: writes the key file of a service account (a key made for the test, never a real
 * one), and answers the token endpoint with an access token when the signed JWT is by that key and asks for the scope.
 * The service behind it ({@link FakeFcmServer}, {@link FakeAnalyticsServer}) adds its own address with {@link #answer}.
 */
abstract class FakeGoogle {

    static final String PROJECT = "javaboard-test";
    private static final String ACCESS_TOKEN = "fake-access-token";

    protected final JsonMapper json = JsonMapper.builder().build();
    private final HttpServer server;
    private final KeyPair keys;
    private final Path credentials;
    private final String email;
    private final String scope;
    public final List<String> assertions = new CopyOnWriteArrayList<>();

    protected FakeGoogle(String account, String scope) {
        this.email = account + "@" + PROJECT + ".iam.gserviceaccount.com";
        this.scope = scope;
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            keys = generator.generateKeyPair();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/token", exchange -> {
                var form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                var assertion = URLDecoder.decode(form.substring(form.indexOf("assertion=") + 10), StandardCharsets.UTF_8);
                assertions.add(assertion);
                boolean ok = verifies(assertion);
                var body = ok ? "{\"access_token\":\"" + ACCESS_TOKEN + "\",\"expires_in\":3600}" : "{\"error\":\"invalid_grant\"}";
                send(exchange, ok ? 200 : 400, body);
            });
            server.start();
            credentials = Files.createTempFile("google-test", ".json");
            credentials.toFile().deleteOnExit();
            var pem = "-----BEGIN PRIVATE KEY-----\n"
                    + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n";
            var file = json.createObjectNode().put("type", "service_account").put("project_id", PROJECT)
                    .put("client_email", email).put("private_key", pem).put("token_uri", baseUrl() + "/token");
            Files.writeString(credentials, json.writeValueAsString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Answers {@code path} for those who bring the access token; others get 401. */
    protected final void answer(String path, HttpHandler handler) {
        server.createContext(path, exchange -> {
            if (("Bearer " + ACCESS_TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                handler.handle(exchange);
            } else {
                send(exchange, 401, "{}");
            }
        });
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public Path credentials() {
        return credentials;
    }

    public String email() {
        return email;
    }

    public void stop() {
        server.stop(0);
    }

    private boolean verifies(String jwt) {
        try {
            var parts = jwt.split("\\.");
            var signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(keys.getPublic());
            signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            var claims = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
            return signature.verify(Base64.getUrlDecoder().decode(parts[2]))
                    && claims.path("iss").asString().equals(email) && claims.path("scope").asString().equals(scope)
                    && claims.path("aud").asString().equals(baseUrl() + "/token");
        } catch (Exception e) {
            return false;
        }
    }

    protected static void send(HttpExchange exchange, int status, String body) throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
