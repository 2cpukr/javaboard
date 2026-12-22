package com.javaboard.service.mcp;

import com.javaboard.dto.common.HiddenCharacters;
import com.javaboard.service.member.signin.UserAgentSummary;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.visitor.VisitorAgent;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which AI app calls, as it says itself: the {@code clientInfo} of the request (current revision) or of the
 * {@code initialize} that opened the conversation (older ones; there are no sessions, so it is remembered by address
 * and User-Agent within the current visitors window), or else what its User-Agent starts with. Anyone can write
 * anything there, so it is only shown to administrators, never used to allow or block (user decision 2026-12-22).
 */
@Component
public class McpAgents {

    static final String META_CLIENT = "io.modelcontextprotocol/clientInfo";
    static final int MAX_LENGTH = 40;
    private static final int MAX_REMEMBERED = 10_000;

    private record Sender(String ipAddress, String product) {
    }

    private record Introduced(String name, Instant at) {
    }

    private final CurrentVisitors visitors;
    private final Map<Sender, Introduced> introduced = new ConcurrentHashMap<>();

    public McpAgents(CurrentVisitors visitors) {
        this.visitors = visitors;
    }

    /** Remembers the app that opens a conversation with {@code initialize}. */
    void introduce(McpCaller caller, JsonNode params) {
        var name = clientName(params.get("clientInfo"));
        var sender = new Sender(caller.ipAddress(), product(caller.userAgent()));
        if (!name.isEmpty() && (introduced.size() < MAX_REMEMBERED || introduced.containsKey(sender))) {
            introduced.put(sender, new Introduced(name, Instant.now()));
        }
    }

    /** The app behind this call; {@code ""} when it does not say. */
    String of(McpCaller caller, JsonNode params) {
        var meta = params.get("_meta");
        var said = meta == null ? "" : clientName(meta.get(META_CLIENT));
        if (!said.isEmpty()) {
            return said;
        }
        var product = product(caller.userAgent());
        var opened = introduced.computeIfPresent(new Sender(caller.ipAddress(), product),
                (sender, before) -> new Introduced(before.name(), Instant.now()));
        return opened != null ? opened.name() : product;
    }

    private static String clientName(JsonNode info) {
        if (info == null || !info.isObject()) {
            return "";
        }
        var title = shown(info.get("title"));
        return title.isEmpty() ? shown(info.get("name")) : title;
    }

    private static String shown(JsonNode text) {
        return text != null && text.isString() ? clean(text.asString()) : "";
    }

    /** {@code openai-mcp/1.0.0 (ChatGPT)} → {@code openai-mcp}; a browser's User-Agent by its robot or browser name. */
    static String product(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "";
        }
        if (userAgent.startsWith("Mozilla/")) {
            var robot = VisitorAgent.robotName(userAgent);
            return robot.isEmpty() ? UserAgentSummary.of(userAgent) : robot;
        }
        return clean(userAgent.strip().split("[/\\s(]", 2)[0]);
    }

    /** Without characters that show nothing or turn the text around, at most {@value #MAX_LENGTH} long. */
    private static String clean(String text) {
        var cleaned = new StringBuilder();
        text.codePoints().filter(codePoint -> !HiddenCharacters.hidden(codePoint)).limit(MAX_LENGTH)
                .forEach(cleaned::appendCodePoint);
        return cleaned.toString().strip();
    }

    @JobLabel("AI 앱 이름 기억 정리")
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void forgetOld() {
        var since = Instant.now().minus(visitors.window());
        introduced.values().removeIf(app -> !app.at().isAfter(since));
    }
}
