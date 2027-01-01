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
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Stands in for Google on 127.0.0.1: answers the token endpoint as {@link #token} says. The service behind it
 * ({@link FakeFcmServer}, {@link FakeAnalyticsServer}) adds its own address with {@link #answer}.
 */
abstract class FakeGoogle {

    protected static final String ACCESS_TOKEN = "fake-access-token";

    protected final JsonMapper json = JsonMapper.builder().build();
    protected final HttpServer server;

    protected FakeGoogle() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/token", exchange -> {
            var body = token(fields(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            send(exchange, body != null ? 200 : 400, body != null ? body : "{\"error\":\"invalid_grant\"}");
        });
        server.start();
    }

    /** The token endpoint's answer to a form; {@code null}: refused. */
    protected abstract String token(Map<String, String> form);

    /** The fields of a form or a query string. */
    protected static Map<String, String> fields(String encoded) {
        return Arrays.stream(encoded.split("&")).map(field -> field.split("=", 2))
                .collect(Collectors.toMap(field -> field[0], field -> URLDecoder.decode(field[1], StandardCharsets.UTF_8)));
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

    public void stop() {
        server.stop(0);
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
