package com.javaboard.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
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

/**
 * Asks an AI one question and gets JSON back. It speaks the "chat completions" form of OpenAI, which DeepSeek (the
 * default) takes too, so another AI is a change of {@code JAVABOARD_AI_URL}, {@code JAVABOARD_AI_MODEL} and
 * {@code JAVABOARD_AI_API_KEY}. All three come from the environment, never the database: whoever could change the
 * address on an admin screen would be sent the key. The key and what was asked are never written to a log.
 * Uses no database: call it outside a transaction.
 */
@Component
public class AiChat {

    /** The AI cannot answer now (busy, down, not reached): the same question may be asked again later. */
    public static class Unavailable extends RuntimeException {
        Unavailable(String reason) {
            super(reason);
        }
    }

    /** The AI refuses the site itself (key, balance, model name): asking again changes nothing until someone acts. */
    public static class Refused extends RuntimeException {
        Refused(int status) {
            super("HTTP " + status);
        }
    }

    static final int TIMEOUT_SECONDS = 40;
    private static final int MAX_BYTES = 256 * 1024;
    private static final Logger log = LoggerFactory.getLogger(AiChat.class);

    private final String url;
    private final String model;
    private final String key;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    public AiChat(@Value("${javaboard.ai.url:https://api.deepseek.com}") String url,
                  @Value("${javaboard.ai.model:deepseek-flash}") String model,
                  @Value("${javaboard.ai.api-key:}") String key) {
        this.url = url.strip().replaceFirst("/+$", "");
        this.model = model.strip();
        this.key = key.strip();
    }

    /** Whether a key is set. */
    public boolean configured() {
        return !key.isEmpty();
    }

    /**
     * The AI's answer as a JSON object; an empty object when it wrote something else. {@code rules} must ask for JSON.
     *
     * @param maxTokens the longest answer paid for
     */
    public JsonNode ask(String rules, String question, int maxTokens) {
        var response = send(body(rules, question, maxTokens));
        int status = response.statusCode();
        if (status == 429 || status >= 500) {
            throw new Unavailable("HTTP " + status);
        }
        if (status != 200) {
            log.warn("The AI refused a question: HTTP {}", status);
            throw new Refused(status);
        }
        try {
            var answer = json.readTree(json.readTree(response.body()).path("choices").path(0).path("message")
                    .path("content").asString(""));
            return answer != null && answer.isObject() ? answer : json.createObjectNode();
        } catch (JacksonException e) {
            return json.createObjectNode();
        }
    }

    private String body(String rules, String question, int maxTokens) {
        var body = json.createObjectNode();
        body.put("model", model);
        var messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", rules);
        messages.addObject().put("role", "user").put("content", question);
        body.putObject("response_format").put("type", "json_object");
        // The one place the forms differ: DeepSeek and OpenAI think (and are paid for it, out of the same limit) unless told not to.
        if (url.contains("deepseek")) {
            body.put("max_tokens", maxTokens);
            body.putObject("thinking").put("type", "disabled");
        } else {
            body.put("max_completion_tokens", maxTokens);
            if (url.contains("openai.com")) {
                body.put("reasoning_effort", "none");
            }
        }
        return json.writeValueAsString(body);
    }

    private HttpResponse<String> send(String body) {
        try {
            return http.send(HttpRequest.newBuilder(URI.create(url + "/chat/completions"))
                            .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                            .header("Content-Type", "application/json").header("Authorization", "Bearer " + key)
                            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES));
        } catch (IOException e) {
            throw new Unavailable(e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable("interrupted");
        }
    }
}
