package com.javaboard.service.ai;

import com.javaboard.service.web.WholeAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Calls an AI's address, and tells an AI that does not answer now from one that refuses. Nothing sent is written to a log. */
class AiHttp {

    static final int TIMEOUT_SECONDS = 40;
    private static final Logger log = LoggerFactory.getLogger(AiHttp.class);

    private final String name;
    private final int maxBytes;
    private final Duration limit;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();

    /** @param maxBytes the longest answer read */
    AiHttp(String name, int maxBytes) {
        this(name, maxBytes, Duration.ofSeconds(TIMEOUT_SECONDS));
    }

    /** @param limit how long the whole answer may take, its body too */
    AiHttp(String name, int maxBytes, Duration limit) {
        this.name = name;
        this.maxBytes = maxBytes;
        this.limit = limit;
    }

    static HttpRequest.Builder post(String url, String json) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json));
    }

    /** The answer, with status 200. */
    HttpResponse<String> send(HttpRequest.Builder request) {
        return send(request, limit);
    }

    /** As {@link #send(HttpRequest.Builder)}, but waiting no longer than {@code limit}. */
    HttpResponse<String> send(HttpRequest.Builder request, Duration limit) {
        try {
            var response = WholeAnswer.of(http, request.build(),
                    HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), maxBytes), limit);
            int status = response.statusCode();
            if (status == 429 || status >= 500) {
                throw new AiChat.Unavailable("HTTP " + status);
            }
            if (status != 200) {
                log.warn("{} refused a question: HTTP {}", name, status);
                throw new AiChat.Refused(status);
            }
            return response;
        } catch (IOException e) {
            throw new AiChat.Unavailable(e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiChat.Unavailable("interrupted");
        }
    }
}
