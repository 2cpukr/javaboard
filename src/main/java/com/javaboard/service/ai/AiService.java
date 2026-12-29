package com.javaboard.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * One AI: OpenAI and DeepSeek take "chat completions", Claude its own "messages". The key and what was asked are never written
 * to a log.
 */
class AiService {

    static final int TIMEOUT_SECONDS = 40;
    private static final String CLAUDE_VERSION = "2026-10-21";
    private static final int MAX_BYTES = 256 * 1024;
    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final String id;
    private final String name;
    private final String url;
    private final String model;
    private final String key;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    AiService(String id, String name, String url, String model, String key) {
        this.id = id;
        this.name = name;
        this.url = url.strip().replaceFirst("/+$", "");
        this.model = model.strip();
        this.key = key.strip();
    }

    /** Its name in the setting. */
    String id() {
        return id;
    }

    String name() {
        return name;
    }

    String model() {
        return model;
    }

    /** The environment variable its key is read from. */
    String keyName() {
        return "JAVABOARD_" + id.toUpperCase(Locale.ROOT) + "_API_KEY";
    }

    /** Whether a key is set. */
    boolean configured() {
        return !key.isEmpty();
    }

    /**
     * Asks; {@code rules} must ask for JSON.
     *
     * @param maxTokens the longest answer paid for
     */
    AiAnswer ask(String rules, String question, int maxTokens) {
        var response = send(body(rules, question, maxTokens));
        int status = response.statusCode();
        if (status == 429 || status >= 500) {
            throw new AiChat.Unavailable("HTTP " + status);
        }
        if (status != 200) {
            log.warn("{} refused a question: HTTP {}", name, status);
            throw new AiChat.Refused(status);
        }
        var body = parsed(response.body());
        var used = body.path("usage");
        return new AiAnswer(parsed(object(written(body))), used.path(claude() ? "input_tokens" : "prompt_tokens").asLong(0),
                used.path(claude() ? "output_tokens" : "completion_tokens").asLong(0));
    }

    /** The JSON object {@code text} is; an empty one when it is something else. */
    private JsonNode parsed(String text) {
        try {
            var node = json.readTree(text);
            return node != null && node.isObject() ? node : json.createObjectNode();
        } catch (JacksonException e) {
            return json.createObjectNode();
        }
    }

    private boolean claude() {
        return id.equals("claude");
    }

    /** What the AI wrote, wherever its form puts it. */
    private String written(JsonNode response) {
        if (!claude()) {
            return response.path("choices").path(0).path("message").path("content").asString("");
        }
        return response.path("content").valueStream().filter(block -> block.path("type").asString("").equals("text"))
                .map(block -> block.path("text").asString("")).collect(Collectors.joining());
    }

    /** The JSON object in {@code text}: some put it in a code block though told to write nothing else. */
    private static String object(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        return start < 0 || end < start ? "null" : text.substring(start, end + 1);
    }

    private String body(String rules, String question, int maxTokens) {
        var body = json.createObjectNode();
        body.put("model", model);
        var messages = body.putArray("messages");
        if (claude()) {
            body.put("system", rules);
        } else {
            messages.addObject().put("role", "system").put("content", rules);
            body.putObject("response_format").put("type", "json_object");
        }
        messages.addObject().put("role", "user").put("content", question);
        // They think (and are paid for it, out of the same limit) unless told not to, each in its own words.
        if (id.equals("openai")) {
            body.put("max_completion_tokens", maxTokens);
            if (url.contains("openai.com")) {
                body.put("reasoning_effort", "none");
            }
        } else {
            body.put("max_tokens", maxTokens);
            body.putObject("thinking").put("type", "disabled");
        }
        return json.writeValueAsString(body);
    }

    private HttpResponse<String> send(String body) {
        var request = HttpRequest.newBuilder(URI.create(url + (claude() ? "/messages" : "/chat/completions")))
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (claude()) {
            request.header("x-api-key", key).header("anthropic-version", CLAUDE_VERSION);
        } else {
            request.header("Authorization", "Bearer " + key);
        }
        try {
            return http.send(request.build(),
                    HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES));
        } catch (IOException e) {
            throw new AiChat.Unavailable(e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiChat.Unavailable("interrupted");
        }
    }
}
