package com.javaboard.service.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * What texts mean, as {@value #DIMENSIONS} numbers each: texts that say the same in other words get numbers near each other.
 * Made by the service at {@code javaboard.ai.embedding.*} (OpenAI's "embeddings" form, which local servers take too;
 * OpenAI's address unless set). Without a key of its own it takes the one of {@code javaboard.ai.openai.*}, but only
 * where both have the same address: a key is never sent to another service than it was given for. Counted in the usage
 * statistics as {@value #NAME}.
 */
@Component
public class AiEmbedding {

    public static final int DIMENSIONS = 1024;
    /** Its name in the usage statistics. */
    public static final String NAME = "글 벡터";
    /** A search goes on by its words alone when its numbers take longer. */
    static final Duration SEARCH_LIMIT = Duration.ofSeconds(5);
    private static final Duration LIMIT = Duration.ofSeconds(AiHttp.TIMEOUT_SECONDS);
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    private final AiUsage usage;
    private final String url;
    private final String model;
    private final String key;
    private final BigDecimal price;
    private final AiHttp http = new AiHttp(NAME, MAX_BYTES);
    private final JsonMapper json = JsonMapper.builder().build();

    public AiEmbedding(AiUsage usage, @Value("${javaboard.ai.embedding.url:https://api.openai.com/v1}") String url,
                       @Value("${javaboard.ai.embedding.model:text-embedding-3-small}") String model,
                       @Value("${javaboard.ai.embedding.api-key:}") String key,
                       @Value("${javaboard.ai.embedding.price:0.02}") BigDecimal price,
                       @Value("${javaboard.ai.openai.url:https://api.openai.com/v1}") String openAiUrl,
                       @Value("${javaboard.ai.openai.api-key:}") String openAiKey) {
        this.usage = usage;
        this.url = address(url);
        this.model = model.strip();
        this.key = key.isBlank() && this.url.equals(address(openAiUrl)) ? openAiKey.strip() : key.strip();
        this.price = price;
    }

    private static String address(String url) {
        return url.strip().replaceFirst("/+$", "");
    }

    /** Numbers of one model are never compared with another's. */
    public String model() {
        return model;
    }

    /** A service of one's own may need no key. */
    public boolean configured() {
        return !key.isEmpty() || !openAi();
    }

    /** Dollars for a million tokens. */
    public BigDecimal price() {
        return price;
    }

    private boolean openAi() {
        return url.contains("openai.com");
    }

    /**
     * The numbers of each text, in the same order. Waits for the service: call it outside a transaction.
     *
     * @throws AiChat.Unavailable no answer now, or not one number list a text
     * @throws AiChat.Refused     the key, the model or a text was refused
     */
    public List<float[]> of(List<String> texts) {
        return of(texts, LIMIT);
    }

    /** The numbers of what somebody searches for and waits: as {@link #of}, but {@link #SEARCH_LIMIT} at most. */
    public float[] ofSearch(String words) {
        return of(List.of(words), SEARCH_LIMIT).getFirst();
    }

    private List<float[]> of(List<String> texts, Duration limit) {
        try {
            var answer = parsed(http.send(request(texts), limit).body());
            var tokens = answer.path("usage").path("prompt_tokens").asLong(0);
            usage.counted(NAME, tokens, price.multiply(BigDecimal.valueOf(tokens)).longValue());
            return numbers(answer.path("data"), texts.size());
        } catch (AiChat.Unavailable | AiChat.Refused e) {
            usage.failed(NAME);
            throw e;
        }
    }

    private java.net.http.HttpRequest.Builder request(List<String> texts) {
        var body = json.createObjectNode().put("model", model).put("encoding_format", "float");
        if (openAi()) {
            // Others give the length they were made with, and some refuse to be asked.
            body.put("dimensions", DIMENSIONS);
        }
        var input = body.putArray("input");
        texts.forEach(input::add);
        var request = AiHttp.post(url + "/embeddings", json.writeValueAsString(body));
        return key.isEmpty() ? request : request.header("Authorization", "Bearer " + key);
    }

    private JsonNode parsed(String text) {
        try {
            return json.readTree(text);
        } catch (JacksonException e) {
            throw new AiChat.Unavailable("no JSON");
        }
    }

    private static List<float[]> numbers(JsonNode data, int texts) {
        var found = new ArrayList<float[]>(java.util.Collections.nCopies(texts, null));
        for (var one : data) {
            int index = one.path("index").asInt(-1);
            var numbers = one.path("embedding");
            if (index < 0 || index >= texts || numbers.size() != DIMENSIONS) {
                throw new AiChat.Unavailable("숫자 " + numbers.size() + "개, 필요한 것은 " + DIMENSIONS + "개");
            }
            var values = new float[DIMENSIONS];
            for (int i = 0; i < DIMENSIONS; i++) {
                values[i] = (float) numbers.get(i).asDouble();
            }
            found.set(index, values);
        }
        if (found.contains(null)) {
            throw new AiChat.Unavailable("글 " + texts + "개 가운데 일부만 답함");
        }
        return found;
    }
}
