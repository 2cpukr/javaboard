package com.javaboard.service.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What an AI is sent and how its answers are taken (a stand-in here). */
class AiServiceTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String content = "{\"title\":\"제목\"}";
    private volatile JsonNode asked;
    private volatile String key;
    private final CountDownLatch late = new CountDownLatch(1);

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            asked = json.readTree(exchange.getRequestBody().readAllBytes());
            key = exchange.getRequestHeaders().getFirst("Authorization");
            var body = json.createObjectNode();
            body.putArray("content").add(json.createObjectNode().put("type", "thinking").put("thinking", "{"))
                    .add(json.createObjectNode().put("type", "text").put("text", content));
            claudeKey = exchange.getRequestHeaders().getFirst("x-api-key");
            version = exchange.getRequestHeaders().getFirst("anthropic-version");
            body.putArray("choices").addObject().putObject("message").put("content", content);
            body.putObject("usage").put("prompt_tokens", 31).put("completion_tokens", 7).put("input_tokens", 41).put("output_tokens", 9);
            var bytes = json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(exchange.getRequestURI().getPath().endsWith(claudeKey == null ? "/chat/completions" : "/messages") ? status : 404, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    private String claudeKey;
    private String version;

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private AiService ai(String path) {
        return new AiService(path.contains("deepseek") ? "deepseek" : path.contains("claude") ? "claude" : "openai", "AI", "http://127.0.0.1:" + server.getAddress().getPort() + path, "small-model", "test-key");
    }

    @Test
    void deepseekIsToldNotToThinkAndOthersAreAskedTheirWay() {
        assertThat(ai("/deepseek/").ask("규칙", "질문", List.of(), 300).json().path("title").asString()).isEqualTo("제목");
        assertThat(key).isEqualTo("Bearer test-key");
        assertThat(asked.path("model").asString()).isEqualTo("small-model");
        assertThat(asked.path("messages").path(1).path("content").asString()).isEqualTo("질문");
        assertThat(asked.path("thinking").path("type").asString()).isEqualTo("disabled");
        assertThat(asked.path("max_tokens").asInt()).isEqualTo(300);
        ai("/v1").ask("규칙", "질문", List.of(), 300);
        assertThat(asked.has("thinking")).isFalse();
        assertThat(asked.path("max_completion_tokens").asInt()).isEqualTo(300);
        assertThat(asked.has("reasoning_effort")).isFalse();
        ai("/api.openai.com/v1").ask("규칙", "질문", List.of(), 300);
        assertThat(asked.path("reasoning_effort").asString()).isEqualTo("none");
    }

    @Test
    void claudeIsAskedInItsOwnForm() {
        content = "```json\n{\"title\":\"제목\"}\n```";
        assertThat(ai("/claude/v1").ask("규칙", "질문", List.of(), 300).json().path("title").asString()).isEqualTo("제목");
        assertThat(claudeKey).isEqualTo("test-key");
        assertThat(key).isNull();
        assertThat(version).isNotBlank();
        assertThat(asked.path("system").asString()).isEqualTo("규칙");
        assertThat(asked.path("messages").size()).isEqualTo(1);
        assertThat(asked.path("messages").path(0).path("role").asString()).isEqualTo("user");
        assertThat(asked.path("thinking").path("type").asString()).isEqualTo("disabled");
        assertThat(asked.path("max_tokens").asInt()).isEqualTo(300);
        assertThat(asked.has("response_format")).isFalse();
    }

    /** The picture comes before the words, each AI's own way; the bytes are 1, 2, 3. */
    @Test
    void picturesAreSentWithTheQuestion() {
        var pictures = List.of(new AiImage("image/webp", new byte[] {1, 2, 3}));
        ai("/v1").ask("규칙", "질문", pictures, 300);
        var parts = asked.path("messages").path(1).path("content");
        assertThat(parts.size()).isEqualTo(2);
        assertThat(parts.path(0).path("type").asString()).isEqualTo("image_url");
        assertThat(parts.path(0).path("image_url").path("url").asString()).isEqualTo("data:image/webp;base64,AQID");
        assertThat(parts.path(1).path("text").asString()).isEqualTo("질문");
        ai("/claude/v1").ask("규칙", "질문", pictures, 300);
        parts = asked.path("messages").path(0).path("content");
        assertThat(parts.path(0).path("type").asString()).isEqualTo("image");
        assertThat(parts.path(0).path("source").path("type").asString()).isEqualTo("base64");
        assertThat(parts.path(0).path("source").path("media_type").asString()).isEqualTo("image/webp");
        assertThat(parts.path(0).path("source").path("data").asString()).isEqualTo("AQID");
        assertThat(parts.path(1).path("type").asString()).isEqualTo("text");
    }

    @Test
    void theTokensAreThoseTheAiCounted() {
        assertThat(ai("/v1").ask("규칙", "질문", List.of(), 300)).extracting(AiAnswer::inputTokens, AiAnswer::outputTokens).containsExactly(31L, 7L);
        assertThat(ai("/claude/v1").ask("규칙", "질문", List.of(), 300)).extracting(AiAnswer::inputTokens, AiAnswer::outputTokens).containsExactly(41L, 9L);
    }

    @Test
    void anAnswerThatIsNoObjectIsEmpty() {
        for (var written : new String[]{"미안하지만", "[1]", "", "   "}) {
            content = written;
            assertThat(ai("/v1").ask("규칙", "질문", List.of(), 300).json().isEmpty()).as(written).isTrue();
        }
    }

    @Test
    void askingAgainLaterOnlyHelpsWhenTheAiIsBusy() {
        for (int busy : new int[]{429, 500, 503}) {
            status = busy;
            assertThatThrownBy(() -> ai("/v1").ask("규칙", "질문", List.of(), 300)).isInstanceOf(AiChat.Unavailable.class);
        }
        for (int refused : new int[]{400, 401, 402}) {
            status = refused;
            assertThatThrownBy(() -> ai("/v1").ask("규칙", "질문", List.of(), 300)).isInstanceOf(AiChat.Refused.class);
        }
        server.stop(0);
        assertThatThrownBy(() -> ai("/v1").ask("규칙", "질문", List.of(), 300)).isInstanceOf(AiChat.Unavailable.class);
    }

    /** DeepSeek sends its headers at once and empty lines while it is busy; {@link AiChat} then asks the other AI. */
    @Test
    void anAnswerWhoseTextComesTooLateIsUnavailable() {
        server.createContext("/late", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write('\n');
            exchange.getResponseBody().flush();
            try {
                late.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        var http = new AiHttp("AI", 1_000, Duration.ofMillis(500));
        try {
            assertThatThrownBy(() -> http.send(AiHttp.post("http://127.0.0.1:" + server.getAddress().getPort() + "/late", "{}")))
                    .isInstanceOf(AiChat.Unavailable.class).hasMessage("HttpTimeoutException");
        } finally {
            late.countDown();
        }
    }
}
