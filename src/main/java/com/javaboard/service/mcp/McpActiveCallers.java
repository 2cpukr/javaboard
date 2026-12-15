package com.javaboard.service.mcp;

import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who is using the MCP connector now ("지금 MCP 사용 중"): members and visitor addresses that called a tool within the
 * current visitors window ({@link CurrentVisitors#WINDOW_KEY}, the same minutes as the site's current visitors). MCP
 * keeps no connection open, so a caller counts as long as their last call is that recent. Kept in this server's
 * memory only (no query, no write; with several servers each counts its own callers); at most {@value #MAX_CALLERS}
 * callers are remembered.
 */
@Component
public class McpActiveCallers {

    static final int MAX_CALLERS = 100_000;

    /** Members and visitor addresses using the connector now. */
    public record Active(long members, long addresses) {
    }

    private record Caller(Long userId, String ipAddress) {
    }

    private final CurrentVisitors visitors;
    private final ConcurrentHashMap<Caller, Instant> lastCalls = new ConcurrentHashMap<>();

    public McpActiveCallers(CurrentVisitors visitors) {
        this.visitors = visitors;
    }

    /** A call by a member ({@code userId}) or, without one, a visitor address. */
    public void called(Long userId, String ipAddress) {
        var caller = userId != null ? new Caller(userId, null) : new Caller(null, ipAddress);
        if (lastCalls.size() >= MAX_CALLERS && !lastCalls.containsKey(caller)) {
            forgetOld();
            if (lastCalls.size() >= MAX_CALLERS) {
                return;
            }
        }
        lastCalls.put(caller, Instant.now());
    }

    /** The callers within the window now. */
    public Active now() {
        var since = Instant.now().minus(visitors.window());
        long members = 0;
        long addresses = 0;
        for (var entry : lastCalls.entrySet()) {
            if (entry.getValue().isAfter(since)) {
                if (entry.getKey().userId() != null) {
                    members++;
                } else {
                    addresses++;
                }
            }
        }
        return new Active(members, addresses);
    }

    @JobLabel("MCP 사용 중 기록 정리")
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void forgetOld() {
        var since = Instant.now().minus(visitors.window());
        lastCalls.values().removeIf(at -> !at.isAfter(since));
    }
}
