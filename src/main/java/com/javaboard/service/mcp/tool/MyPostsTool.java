package com.javaboard.service.mcp.tool;

import com.javaboard.service.board.MyBoardActivityService;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** The member's own posts, newest first, on the boards open to AI apps that they may read (as 마이페이지 lists them). */
@Component
@Order(11)
public class MyPostsTool implements McpTool {

    private final MyBoardActivityService activity;
    private final McpBoards boards;

    public MyPostsTool(MyBoardActivityService activity, McpBoards boards) {
        this.activity = activity;
        this.boards = boards;
    }

    @Override
    public String name() {
        return "my_posts";
    }

    @Override
    public String title() {
        return "내 글";
    }

    @Override
    public String description() {
        return "List your own posts, newest first (20 a page).";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of("page", Map.of("type", "integer", "minimum", 1, "maximum", 1000,
                        "description", "Page, from 1")));
    }

    @Override
    public boolean membersOnly() {
        return true;
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var mine = activity.articles(caller.authentication(), caller.userId(), null, null,
                (int) arguments.number("page", 1, 1000, 1));
        var rows = mine.rows().stream().filter(row -> boards.openCode(row.boardCode())).map(row -> {
            var item = new LinkedHashMap<String, Object>();
            item.put("board", row.boardCode());
            item.put("id", row.articleId());
            item.put("title", row.title());
            item.put("date", row.date());
            item.put("comments", row.comments());
            item.put("url", caller.link(row.path()));
            return item;
        }).toList();
        var content = new LinkedHashMap<String, Object>();
        content.put("page", mine.navigation().current());
        content.put("pages", mine.navigation().total());
        content.put("posts", rows);
        return new Result(content, null);
    }
}
