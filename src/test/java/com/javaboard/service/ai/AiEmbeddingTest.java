package com.javaboard.service.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** How texts are sent for their numbers and how the answer is taken (a stand-in here). */
class AiEmbeddingTest {

    private final AiUsage usage = mock(AiUsage.class);
    private HttpServer server;
    private volatile String answer;
    private volatile String asked;
    private volatile String key;
    private volatile int status = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            asked = exchange.getRequestURI().getPath() + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            key = exchange.getRequestHeaders().getFirst("Authorization");
            var bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private AiEmbedding at(String path, String key) {
        return new AiEmbedding(usage, "http://127.0.0.1:" + server.getAddress().getPort() + path, "small-model", key, new BigDecimal("0.02"));
    }

    private static String numbers(int index, String first, int length) {
        return "{\"index\":" + index + ",\"embedding\":[" + first + ",0".repeat(length - 1) + "]}";
    }

    private static String data(String... numbers) {
        return "{\"data\":[" + String.join(",", numbers) + "],\"usage\":{\"prompt_tokens\":1000}}";
    }

    @Test
    void eachTextGetsItsOwnNumbersAndTheTokensAreCounted() {
        answer = data(numbers(1, "0.5", 1024), numbers(0, "0.25", 1024));
        var found = at("/v1/", "test-key").of(List.of("하나", "둘"));
        assertThat(found.get(0)[0]).isEqualTo(0.25f);
        assertThat(found.get(1)[0]).isEqualTo(0.5f);
        assertThat(asked).startsWith("/v1/embeddings ").contains("small-model", "[\"하나\",\"둘\"]").doesNotContain("dimensions");
        assertThat(key).isEqualTo("Bearer test-key");
        verify(usage).counted(AiEmbedding.NAME, 1000L, 20L);
        at("/api.openai.com/v1", "test-key").of(List.of("하나", "둘"));
        assertThat(asked).contains("\"dimensions\":1024");
    }

    @Test
    void oneOfTheSitesOwnNeedsNoKey() {
        answer = data(numbers(0, "1", 1024));
        at("/v1", "").of(List.of("하나"));
        assertThat(key).isNull();
        assertThat(at("/v1", "").configured()).isTrue();
        assertThat(at("/api.openai.com/v1", " ").configured()).isFalse();
    }

    @Test
    void numbersThatDoNotFitAreNotTaken() {
        for (var wrong : List.of(data(numbers(0, "1", 1536)), data(numbers(1, "1", 1024)), data(), "<html>")) {
            answer = wrong;
            assertThatThrownBy(() -> at("/v1", "k").of(List.of("하나"))).as(wrong.substring(0, 6)).isInstanceOf(AiChat.Unavailable.class);
        }
        status = 401;
        assertThatThrownBy(() -> at("/v1", "k").of(List.of("하나"))).isInstanceOf(AiChat.Refused.class);
    }
}
