package com.javaboard.service.mcp;

import com.javaboard.service.web.PublicAddresses;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/** Which client ID metadata document addresses the server will read, and which network addresses it will call. */
class McpClientDocumentsTest {

    @Test
    void onlyPlainHttpsAddressesWithAPathAreRead() {
        assertThat(McpClientDocuments.checkedAddress("https://app.example.com/oauth/client.json")).isPresent();
        for (var refused : new String[]{"http://app.example.com/client.json", "https://app.example.com",
                "https://app.example.com/", "https://app.example.com:8443/client.json",
                "https://user@app.example.com/client.json", "https://app.example.com/client.json?x=1",
                "https://app.example.com/client.json#top", "https://127.0.0.1/client.json",
                "https://[::1]/client.json", "https://localhost/client.json", "https://intranet/client.json",
                "https://app.localhost/client.json", "https://app.example.com/a/../client.json",
                "https://app.example.com/" + "a".repeat(260), null}) {
            assertThat(McpClientDocuments.checkedAddress(refused)).as(String.valueOf(refused)).isEmpty();
        }
    }

    @Test
    void privateAndSpecialNetworksAreNeverCalled() throws Exception {
        for (var refused : new String[]{"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.132", "169.254.169.254",
                "100.64.0.1", "0.0.0.0", "224.0.0.1", "198.18.0.1", "::1", "fd00::1", "fe80::1"}) {
            assertThat(PublicAddresses.isPublic(InetAddress.getByName(refused))).as(refused).isFalse();
        }
        for (var allowed : new String[]{"8.8.8.8", "203.0.113.5", "2606:4700::1111"}) {
            assertThat(PublicAddresses.isPublic(InetAddress.getByName(allowed))).as(allowed).isTrue();
        }
    }

    @Test
    void readsNothingWhenJavaDoesNotKeepLookedUpAddresses() {
        assertThat(PublicAddresses.keepsChecked()).isTrue();
        System.setProperty("sun.net.inetaddr.ttl", "0");
        try {
            assertThat(PublicAddresses.keepsChecked()).isFalse();
            assertThat(new McpClientDocuments().read(URI.create("https://app.example.com/client.json"))).isEmpty();
        } finally {
            System.clearProperty("sun.net.inetaddr.ttl");
        }
    }

    @Test
    void aDocumentIsReadWholeWithinTheTimeAndSizeOrNotAtAll() throws Exception {
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        var closing = new CountDownLatch(1);
        server.createContext("/good", exchange -> {
            exchange.getResponseHeaders().add("Cache-Control", "public, max-age=600");
            answer(exchange, "{\"client_name\":\"앱\"}");
        });
        server.createContext("/large", exchange -> answer(exchange, "x".repeat(McpClientDocuments.MAX_BYTES + 1)));
        server.createContext("/slow", exchange -> {
            exchange.sendResponseHeaders(200, 100);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
            await(closing);
        });
        server.start();
        try {
            var documents = new McpClientDocuments(Duration.ofSeconds(2));
            var base = "http://127.0.0.1:" + server.getAddress().getPort();
            var good = documents.inTime(() -> documents.fetch(URI.create(base + "/good"))).orElseThrow();
            assertThat(good.json()).isEqualTo("{\"client_name\":\"앱\"}");
            assertThat(good.maxAge()).contains(Duration.ofMinutes(10));
            assertThat(documents.inTime(() -> documents.fetch(URI.create(base + "/large")))).as("too large").isEmpty();
            var started = Instant.now();
            assertThat(documents.inTime(() -> documents.fetch(URI.create(base + "/slow")))).as("never ends").isEmpty();
            assertThat(Duration.between(started, Instant.now())).isLessThan(Duration.ofSeconds(8));
        } finally {
            closing.countDown();
            server.stop(0);
        }
    }

    @Test
    void onlyAFewDocumentsAreReadAtOnce() throws Exception {
        var documents = new McpClientDocuments(Duration.ofMillis(100));
        var ending = new CountDownLatch(1);
        var document = Optional.of(new McpClientDocuments.Document("{}", Optional.empty()));
        for (int i = 0; i < McpClientDocuments.MAX_AT_ONCE; i++) {
            // Late and deaf to being cut off, as a slow name lookup is: it keeps its place.
            assertThat(documents.inTime(() -> {
                await(ending);
                return document;
            })).isEmpty();
        }
        assertThat(documents.inTime(() -> document)).as("no place left").isEmpty();
        ending.countDown();
        var until = Instant.now().plusSeconds(10);
        var read = documents.inTime(() -> document);
        while (read.isEmpty() && Instant.now().isBefore(until)) {
            Thread.sleep(20);
            read = documents.inTime(() -> document);
        }
        assertThat(read).as("places are free again").isPresent();
    }

    private static void answer(HttpExchange exchange, String text) throws IOException {
        var bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, bytes.length);
        try (var body = exchange.getResponseBody()) {
            body.write(bytes);
        }
    }

    /** Waits whatever interrupts it. */
    private static void await(CountDownLatch latch) {
        while (latch.getCount() > 0) {
            try {
                latch.await();
            } catch (InterruptedException cutOff) {
                // waits on
            }
        }
    }
}
