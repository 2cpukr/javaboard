package com.javaboard.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * A stand-in for Cloudflare's Turnstile {@code siteverify}: token {@code good} with the given secret key passes,
 * {@code down} is a server error, anything else is refused. Point {@code javaboard.turnstile.verify-url} at
 * {@link #verifyUrl()} and {@link #stop()} it after the class.
 */
public final class FakeTurnstileServer {

    private final HttpServer server;

    public FakeTurnstileServer(String secretKey) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/siteverify", exchange -> {
            var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int status = body.contains("response=down") ? 500 : 200;
            var answer = body.contains("secret=" + secretKey) && body.contains("response=good")
                    ? "{\"success\":true}" : "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}";
            var bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    public String verifyUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/siteverify";
    }

    public void stop() {
        server.stop(0);
    }
}
