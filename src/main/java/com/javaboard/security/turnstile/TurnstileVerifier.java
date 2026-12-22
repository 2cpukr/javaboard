package com.javaboard.security.turnstile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Asks Cloudflare whether a Turnstile token is good ({@code siteverify}, property {@code javaboard.turnstile.verify-url}).
 * When Cloudflare cannot answer (no connection, timeout, a server error, or it refuses the secret key) the answer is
 * {@link Result#UNAVAILABLE}; {@link TurnstileGate} then decides by place whether to let the visitor through,
 * and {@link TurnstileTrouble} tells administrators.
 */
@Component
public class TurnstileVerifier {

    /** What Cloudflare said. */
    public enum Result { PASSED, FAILED, UNAVAILABLE }

    static final int MAX_TOKEN_LENGTH = 2048;
    private static final Logger log = LoggerFactory.getLogger(TurnstileVerifier.class);
    /** Error codes that mean the site's own setup is wrong, not the visitor. */
    private static final List<String> KEY_ERRORS = List.of("missing-input-secret", "invalid-input-secret");
    private static final String INTERNAL_ERROR = "internal-error";

    private final TurnstileTrouble trouble;
    private final URI verifyUrl;
    private final HttpClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    public TurnstileVerifier(TurnstileTrouble trouble,
            @Value("${javaboard.turnstile.verify-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") URI verifyUrl) {
        this.trouble = trouble;
        this.verifyUrl = verifyUrl;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    public Result verify(String secretKey, String token, String remoteIp) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Result.FAILED;
        }
        var form = Map.of("secret", secretKey, "response", token, "remoteip", remoteIp == null ? "" : remoteIp)
                .entrySet().stream()
                .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        try {
            var response = client.send(HttpRequest.newBuilder(verifyUrl).timeout(Duration.ofSeconds(5))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 500) {
                return unavailable("status " + response.statusCode());
            }
            var body = json.readTree(response.body());
            if (body.path("success").asBoolean(false)) {
                trouble.answered();
                return Result.PASSED;
            }
            for (var code : body.path("error-codes")) {
                if (KEY_ERRORS.contains(code.asString())) {
                    log.warn("Cloudflare Turnstile refused the site's secret key ({})", code.asString());
                    trouble.keyRefused(code.asString());
                    return Result.UNAVAILABLE;
                }
                if (INTERNAL_ERROR.equals(code.asString())) {
                    return unavailable(INTERNAL_ERROR);
                }
            }
            trouble.answered();
            return Result.FAILED;
        } catch (IOException | RuntimeException e) {
            return unavailable(e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return unavailable("interrupted");
        }
    }

    private Result unavailable(String reason) {
        log.warn("Cloudflare Turnstile could not verify ({})", reason);
        trouble.noAnswer(reason);
        return Result.UNAVAILABLE;
    }
}
