package com.javaboard.service.emergency;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * Sends a text message with the site's Telegram bot ({@code sendMessage} of the Bot API). The bot token comes from the
 * environment ({@code JAVABOARD_TELEGRAM_BOT_TOKEN}, property {@code javaboard.telegram.bot-token}), never the
 * database, and is never written to a log or an answer.
 */
@Component
public class TelegramSender {

    /** Whether the message went out, and if not, Telegram's reason (or the kind of connection problem). */
    public record Result(boolean sent, String problem) {
    }

    private static final Logger log = LoggerFactory.getLogger(TelegramSender.class);

    private final String token;
    private final String apiUrl;
    private final HttpClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    public TelegramSender(@Value("${javaboard.telegram.bot-token:}") String token,
                          @Value("${javaboard.telegram.api-url:https://api.telegram.org}") String apiUrl) {
        this.token = token == null ? "" : token.strip();
        this.apiUrl = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    /** Whether a bot token is set. */
    public boolean configured() {
        return !token.isEmpty();
    }

    public Result send(String chatId, String text) {
        if (!configured()) {
            return new Result(false, "봇 토큰이 설정되지 않았습니다.");
        }
        try {
            var body = json.writeValueAsString(Map.of("chat_id", chatId, "text", text, "disable_web_page_preview", true));
            var response = client.send(HttpRequest.newBuilder(URI.create(apiUrl + "/bot" + token + "/sendMessage"))
                            .timeout(Duration.ofSeconds(10))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return new Result(true, null);
            }
            var problem = json.readTree(response.body()).path("description").asString("HTTP " + response.statusCode());
            log.warn("Telegram message not sent: {}", problem);
            return new Result(false, problem);
        } catch (IOException | RuntimeException e) {
            log.warn("Telegram message not sent: {}", e.getClass().getSimpleName());
            return new Result(false, "텔레그램에 연결하지 못했습니다(" + e.getClass().getSimpleName() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(false, "보내는 중에 멈췄습니다.");
        }
    }
}
