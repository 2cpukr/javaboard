package com.javaboard.service.web;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** An answer whose headers come at once and whose body does not is cut off, and the other side sees it. */
class WholeAnswerTest {

    private final CountDownLatch cut = new CountDownLatch(1);
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/whole", exchange -> {
            exchange.sendResponseHeaders(200, 2);
            exchange.getResponseBody().write("ok".getBytes());
            exchange.close();
        });
        // Empty lines while it is busy, as DeepSeek sends them, and never the answer.
        server.createContext("/busy", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (var body = exchange.getResponseBody()) {
                while (true) {
                    body.write('\n');
                    body.flush();
                    Thread.sleep(20);
                }
            } catch (IOException e) {
                cut.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HttpResponse<String> ask(String path, Duration limit) throws IOException, InterruptedException {
        try (var http = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path))
                    .timeout(limit).build();
            return WholeAnswer.of(http, request, HttpResponse.BodyHandlers.ofString(), limit);
        }
    }

    @Test
    void anAnswerInTimeIsGivenAsItIs() throws Exception {
        assertThat(ask("/whole", Duration.ofSeconds(10)).body()).isEqualTo("ok");
    }

    @Test
    void aBodyThatNeverEndsIsCutOff() throws Exception {
        assertThatThrownBy(() -> ask("/busy", Duration.ofMillis(500))).isInstanceOf(HttpTimeoutException.class);
        assertThat(cut.await(10, TimeUnit.SECONDS)).as("the connection is closed").isTrue();
    }

    @Test
    void aServerThatIsNotThereIsAnIOException() {
        server.stop(0);
        assertThatThrownBy(() -> ask("/whole", Duration.ofSeconds(10))).isInstanceOf(IOException.class);
    }
}
