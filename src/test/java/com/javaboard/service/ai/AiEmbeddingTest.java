package com.javaboard.service.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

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
    private volatile Duration slow = Duration.ZERO;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            asked = exchange.getRequestURI().getPath() + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            key = exchange.getRequestHeaders().getFirst("Authorization");
            LockSupport.parkNanos(slow.toNanos());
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

    private static final String OPEN_AI = "https://api.openai.com/v1";

    private String here(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private AiEmbedding at(String path, String key) {
        return at(here(path), key, OPEN_AI, "");
    }

    private AiEmbedding at(String url, String key, String openAiUrl, String openAiKey) {
        return new AiEmbedding(usage, url, "small-model", key, new BigDecimal("0.02"), openAiUrl, openAiKey);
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

    /** Neither the embeddings moved elsewhere nor the answering AI moved elsewhere takes a key to a service it is not for. */
    @Test
    void theKeyOfTheAnsweringAiGoesOnlyToItsOwnAddress() {
        answer = data(numbers(0, "1", 1024));
        at(here("/v1"), "", OPEN_AI, "answering-key").of(List.of("하나"));
        assertThat(key).as("only the embeddings are elsewhere").isNull();
        at(here("/v1"), "", here("/v1/"), "answering-key").of(List.of("하나"));
        assertThat(key).as("both at the same address").isEqualTo("Bearer answering-key");
        at(here("/v1"), "own-key", here("/v1"), "answering-key").of(List.of("하나"));
        assertThat(key).as("a key of its own").isEqualTo("Bearer own-key");

        assertThat(at(OPEN_AI, "", OPEN_AI + "/", "answering-key").configured()).as("both at OpenAI").isTrue();
        assertThat(at(OPEN_AI, "", here("/v1"), "answering-key").configured()).as("only the answering AI is elsewhere").isFalse();
    }

    /** The settings file must not hand the key on by itself: it does not know the addresses. */
    @Test
    void theSettingsFileLeavesTheKeyToTheAddresses() throws IOException {
        var settings = new StandardEnvironment();
        settings.getPropertySources().addFirst(new MapPropertySource("env", Map.of("JAVABOARD_OPENAI_API_KEY", "answering-key")));
        new YamlPropertySourceLoader().load("application", new FileSystemResource("src/main/resources/application.yml"))
                .forEach(settings.getPropertySources()::addLast);
        assertThat(settings.getProperty("javaboard.ai.openai.api-key")).isEqualTo("answering-key");
        assertThat(settings.getProperty("javaboard.ai.embedding.api-key")).isEmpty();
    }

    @Test
    void aSearchDoesNotWaitForASlowService() {
        answer = data(numbers(0, "1", 1024));
        assertThat(at("/v1", "").ofSearch("하나")[0]).isEqualTo(1f);
        slow = AiEmbedding.SEARCH_LIMIT.plusSeconds(3);
        var began = System.nanoTime();
        assertThatThrownBy(() -> at("/v1", "").ofSearch("하나")).isInstanceOf(AiChat.Unavailable.class);
        assertThat(Duration.ofNanos(System.nanoTime() - began)).isBetween(AiEmbedding.SEARCH_LIMIT.minusMillis(100), slow);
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
