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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What an AI is sent and how its answers are taken (a stand-in here). */
class AiChatTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String content = "{\"title\":\"제목\"}";
    private volatile JsonNode asked;
    private volatile String key;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            asked = json.readTree(exchange.getRequestBody().readAllBytes());
            key = exchange.getRequestHeaders().getFirst("Authorization");
            var body = json.createObjectNode();
            body.putArray("choices").addObject().putObject("message").put("content", content);
            var bytes = json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(exchange.getRequestURI().getPath().endsWith("/chat/completions") ? status : 404, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private AiChat ai(String path) {
        return new AiChat("http://127.0.0.1:" + server.getAddress().getPort() + path, "small-model", "test-key");
    }

    @Test
    void deepseekIsToldNotToThinkAndOthersAreAskedTheirWay() {
        assertThat(ai("/deepseek/").ask("규칙", "질문", 300).path("title").asString()).isEqualTo("제목");
        assertThat(key).isEqualTo("Bearer test-key");
        assertThat(asked.path("model").asString()).isEqualTo("small-model");
        assertThat(asked.path("messages").path(1).path("content").asString()).isEqualTo("질문");
        assertThat(asked.path("thinking").path("type").asString()).isEqualTo("disabled");
        assertThat(asked.path("max_tokens").asInt()).isEqualTo(300);
        ai("/v1").ask("규칙", "질문", 300);
        assertThat(asked.has("thinking")).isFalse();
        assertThat(asked.path("max_completion_tokens").asInt()).isEqualTo(300);
        assertThat(asked.has("reasoning_effort")).isFalse();
        ai("/api.openai.com/v1").ask("규칙", "질문", 300);
        assertThat(asked.path("reasoning_effort").asString()).isEqualTo("none");
    }

    @Test
    void anAnswerThatIsNoObjectIsEmpty() {
        for (var written : new String[]{"미안하지만", "[1]", "", "   "}) {
            content = written;
            assertThat(ai("/v1").ask("규칙", "질문", 300).isEmpty()).as(written).isTrue();
        }
    }

    @Test
    void askingAgainLaterOnlyHelpsWhenTheAiIsBusy() {
        for (int busy : new int[]{429, 500, 503}) {
            status = busy;
            assertThatThrownBy(() -> ai("/v1").ask("규칙", "질문", 300)).isInstanceOf(AiChat.Unavailable.class);
        }
        for (int refused : new int[]{400, 401, 402}) {
            status = refused;
            assertThatThrownBy(() -> ai("/v1").ask("규칙", "질문", 300)).isInstanceOf(AiChat.Refused.class);
        }
        server.stop(0);
        assertThatThrownBy(() -> ai("/v1").ask("규칙", "질문", 300)).isInstanceOf(AiChat.Unavailable.class);
    }
}
