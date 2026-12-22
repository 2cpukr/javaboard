package com.javaboard.service.mcp.tool;

import com.javaboard.dto.notification.NotificationFilter;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.notification.NotificationQueryService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The member's notifications, newest first (reading them here does not mark them read). Members only. What they quote
 * follows the rules of the other tools: nothing of a post on a board closed to AI apps, and neither the post titles
 * nor the comments of members who keep their writing away from AI apps.
 */
@Component
@Order(10)
public class MyNotificationsTool implements McpTool {

    private static final Pattern BOARD = Pattern.compile("^/boards/([^/?#]+)");

    private final NotificationQueryService notifications;
    private final McpBoards boards;
    private final McpHiddenMembers hidden;

    public MyNotificationsTool(NotificationQueryService notifications, McpBoards boards, McpHiddenMembers hidden) {
        this.boards = boards;
        this.hidden = hidden;
        this.notifications = notifications;
    }

    @Override
    public String name() {
        return "my_notifications";
    }

    @Override
    public String title() {
        return "내 알림";
    }

    @Override
    public String description() {
        return "List your notifications, newest first (20 a page). They stay unread on the site.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "unread_only", Map.of("type", "boolean", "description", "Only the unread ones"),
                        "page", Map.of("type", "integer", "minimum", 1, "maximum", 100, "description", "Page, from 1")));
    }

    @Override
    public boolean membersOnly() {
        return true;
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var page = notifications.entries(caller.userId(), (int) arguments.number("page", 1, 100, 1),
                arguments.flag("unread_only") ? NotificationFilter.UNREAD : NotificationFilter.ALL);
        var items = page.items().stream().map(entry -> {
            var item = entry.view();
            var board = BOARD.matcher(entry.link());
            boolean onBoard = board.find();
            boolean open = (!onBoard || boards.openCode(board.group(1)))
                    && (entry.post() == null || boards.open(entry.post().boardId()));
            var row = new LinkedHashMap<String, Object>();
            row.put("what", item.sentence());
            if (item.post() != null && open && !keptAway(entry.post().authorId(), caller)) {
                row.put("post", item.post());
            }
            if (item.summary() != null && open) {
                if (!onBoard || !keptAway(entry.actorId(), caller)) {
                    row.put("summary", item.summary());
                } else if (entry.type().quotesComment()) {
                    row.put("summary", ReadPostTool.HIDDEN_COMMENT);
                }
            }
            row.put("read", item.read());
            row.put("date", item.createdAt());
            return row;
        }).toList();
        var content = new LinkedHashMap<String, Object>();
        content.put("unread", page.unread());
        content.put("page", page.nav().current());
        content.put("pages", page.nav().total());
        content.put("notifications", List.copyOf(items));
        content.put("url", caller.link("/notifications"));
        return new Result(content, null);
    }

    /** Whether the member (another one than the caller) keeps their writing away from AI apps. */
    private boolean keptAway(Long memberId, McpCaller caller) {
        return hidden.hidden(memberId) && !memberId.equals(caller.userId());
    }
}
