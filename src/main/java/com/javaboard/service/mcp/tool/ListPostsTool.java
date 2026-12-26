package com.javaboard.service.mcp.tool;

import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.search.SearchQueries;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One page of a board's list, newest first, to whoever sees it on the web, also when only members may read the
 * posts (notices on the first page; {@link McpPostRows}). The same queries as the web list.
 */
@Component
@Order(2)
public class ListPostsTool implements McpTool {

    private final McpBoards boards;
    private final ArticleQueryService articles;
    private final SearchQueries searchQueries;
    private final McpPostRows rows;

    public ListPostsTool(McpBoards boards, ArticleQueryService articles, SearchQueries searchQueries,
                         McpPostRows rows) {
        this.boards = boards;
        this.articles = articles;
        this.searchQueries = searchQueries;
        this.rows = rows;
    }

    @Override
    public String name() {
        return "list_posts";
    }

    @Override
    public String title() {
        return "글 목록";
    }

    @Override
    public String description() {
        return "List the newest posts of a board (one page, newest first). Read a post with read_post.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "board", Map.of("type", "string", "description", "Board code from list_boards"),
                        "page", Map.of("type", "integer", "minimum", 1, "maximum", 1000, "description", "Page, from 1")),
                "required", java.util.List.of("board"));
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var opened = boards.open(arguments.requiredText("board"), caller.authentication());
        McpPostRows.requireList(opened, caller);
        var board = opened.board();
        int page = (int) arguments.number("page", 1, 1000, 1);
        var list = articles.list(board, page, searchQueries.board(null, null).search(), caller.userId(),
                opened.permissions().manage());
        var content = new LinkedHashMap<String, Object>();
        content.put("board", board.getCode());
        content.put("page", list.navigation().current());
        content.put("pages", list.navigation().total());
        content.put("posts", rows.of(caller, board, list));
        return new Result(content, board.getId());
    }
}
