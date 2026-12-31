package com.javaboard.service.ai;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * One AI: OpenAI and DeepSeek take "chat completions", Claude its own "messages". The key and what was asked are never written
 * to a log.
 */
class AiService {

    private static final String CLAUDE_VERSION = "2026-10-21";
    private static final int MAX_BYTES = 256 * 1024;

    private final String id;
    private final String name;
    private final String url;
    private final String model;
    private final String key;
    private final AiHttp http;
    private final JsonMapper json = JsonMapper.builder().build();

    AiService(String id, String name, String url, String model, String key) {
        this.id = id;
        this.name = name;
        this.url = url.strip().replaceFirst("/+$", "");
        this.model = model.strip();
        this.key = key.strip();
        this.http = new AiHttp(name, MAX_BYTES);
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
    AiAnswer ask(String rules, String question, List<AiImage> images, int maxTokens) {
        var response = send(body(rules, question, images, maxTokens));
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

    private String body(String rules, String question, List<AiImage> images, int maxTokens) {
        var body = json.createObjectNode();
        body.put("model", model);
        var messages = body.putArray("messages");
        if (claude()) {
            body.put("system", rules);
        } else {
            messages.addObject().put("role", "system").put("content", rules);
            body.putObject("response_format").put("type", "json_object");
        }
        var asked = messages.addObject().put("role", "user");
        if (images.isEmpty()) {
            asked.put("content", question);
        } else {
            var parts = asked.putArray("content");
            images.forEach(image -> put(image, parts.addObject()));
            parts.addObject().put("type", "text").put("text", question);
        }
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

    private void put(AiImage image, ObjectNode part) {
        var data = Base64.getEncoder().encodeToString(image.bytes());
        if (claude()) {
            part.put("type", "image").putObject("source").put("type", "base64").put("media_type", image.mediaType()).put("data", data);
        } else {
            part.put("type", "image_url").putObject("image_url").put("url", "data:" + image.mediaType() + ";base64," + data);
        }
    }

    private HttpResponse<String> send(String body) {
        var request = AiHttp.post(url + (claude() ? "/messages" : "/chat/completions"), body);
        if (claude()) {
            request.header("x-api-key", key).header("anthropic-version", CLAUDE_VERSION);
        } else {
            request.header("Authorization", "Bearer " + key);
        }
        return http.send(request);
    }
}
