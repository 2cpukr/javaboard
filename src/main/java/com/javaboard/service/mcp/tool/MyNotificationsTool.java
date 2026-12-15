package com.javaboard.service.mcp.tool;

import com.javaboard.dto.notification.NotificationFilter;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.notification.NotificationQueryService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The member's notifications, newest first (reading them here does not mark them read). Members only. */
@Component
@Order(10)
public class MyNotificationsTool implements McpTool {

    private final NotificationQueryService notifications;

    public MyNotificationsTool(NotificationQueryService notifications) {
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
        var page = notifications.page(caller.userId(), (int) arguments.number("page", 1, 100, 1),
                arguments.flag("unread_only") ? NotificationFilter.UNREAD : NotificationFilter.ALL);
        var items = page.items().stream().map(item -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("what", item.sentence());
            if (item.post() != null) {
                row.put("post", item.post());
            }
            if (item.summary() != null) {
                row.put("summary", item.summary());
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
}
