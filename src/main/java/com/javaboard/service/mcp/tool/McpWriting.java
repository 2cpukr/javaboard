package com.javaboard.service.mcp.tool;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.security.RateLimiter;
import com.javaboard.security.mcp.McpRateLimit;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpToolException;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.point.BoardPointSettingsService;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.request.RequestKeys;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

/**
 * What {@link WritePostTool} and {@link WriteCommentTool} do alike once the text passed the site's rules: count it
 * against the member's AI writing limit, write once however often the app sends the same {@value #REQUEST_ID}, and tell
 * the member in the same transaction, since it is published without asking them first.
 */
@Component
class McpWriting {

    static final String REQUEST_ID = "request_id";
    static final Map<String, Object> REQUEST_ID_SCHEMA = Map.of("type", "string", "pattern", "^[A-Za-z0-9_-]{16,64}$",
            "description", "A new random value for each text; send the same one again only when no answer came, and it is not published twice");

    /** The id of what was written, as kept for a repeated request. */
    record Written(Long id) {
    }

    private final McpRateLimit rateLimit;
    private final RequestKeys once;
    private final NotificationService notifications;
    private final McpClientRepository apps;
    private final TransactionTemplate transaction;
    private final PointSettings pointSettings;
    private final BoardPointSettingsService boardPoints;

    McpWriting(McpRateLimit rateLimit, RequestKeys once, NotificationService notifications, McpClientRepository apps,
               TransactionTemplate transaction, PointSettings pointSettings, BoardPointSettingsService boardPoints) {
        this.rateLimit = rateLimit;
        this.once = once;
        this.notifications = notifications;
        this.apps = apps;
        this.transaction = transaction;
        this.pointSettings = pointSettings;
        this.boardPoints = boardPoints;
    }

    /** Refuses where writing would take points: an AI app does not spend the member's (user decision 2026-12-22). */
    void requireFree(Long boardId, ToIntFunction<BoardPointRules> change) {
        var rules = boardPoints.rules(boardId);
        int points = change.applyAsInt(rules);
        if (pointSettings.enabled() && rules.enabled() && points < 0) {
            throw new McpToolException("쓰면 포인트 " + -points + "점이 빠지는 게시판이라 AI가 대신 쓰지 않습니다. 회원이 사이트에서 직접 써 주세요.");
        }
    }

    /**
     * Writes through {@code work}, which returns the new row's id.
     *
     * @param what      what is written and where, for {@link RequestKeys#once} (e.g. {@code mcp-article:free})
     * @param articleId the post the notification is about, from the new row's id
     * @param link      where the member sees it, from the new row's id
     * @param summary   what the member is told was written
     */
    Long write(McpCaller caller, McpArguments arguments, String what, Supplier<Long> work,
               UnaryOperator<Long> articleId, LongFunction<String> link, String summary) {
        rateLimit.write(caller.userId(), caller.ipAddress()).ifPresent(wait -> {
            throw new McpToolException("AI 앱으로 쓸 수 있는 글과 댓글 수를 넘었습니다. " + RateLimiter.seconds(wait) + "초 뒤에 다시 쓸 수 있습니다.");
        });
        var app = apps.findById(caller.clientId()).map(client -> client.getClientName()).orElse("AI 앱");
        return once.once(caller.userId(), arguments.text(REQUEST_ID), what, Written.class, () -> transaction.execute(status -> {
            var id = work.get();
            notifications.notify(caller.userId(), NotificationType.AI_WRITE, null, articleId.apply(id), link.apply(id),
                    app + " · " + summary);
            return new Written(id);
        })).id();
    }
}
