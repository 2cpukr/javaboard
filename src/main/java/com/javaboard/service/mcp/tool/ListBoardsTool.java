package com.javaboard.service.mcp.tool;

import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The boards the AI app may read, by group: their codes are what the other tools take. No query. */
@Component
@Order(1)
public class ListBoardsTool implements McpTool {

    private final McpBoards boards;

    public ListBoardsTool(McpBoards boards) {
        this.boards = boards;
    }

    @Override
    public String name() {
        return "list_boards";
    }

    @Override
    public String title() {
        return "게시판 목록";
    }

    @Override
    public String description() {
        return "List the boards you may read, by group. Use a board's code with list_posts, read_post and search_posts.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object", "properties", Map.of());
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var groups = boards.readable(caller.authentication()).stream().map(group -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("group", group.groupName());
            row.put("boards", group.boards().stream().map(board -> Map.of("code", board.code(), "name", board.name(),
                    "url", caller.link("/boards/" + board.code()))).toList());
            return row;
        }).toList();
        return new Result(Map.of("groups", List.copyOf(groups)), null);
    }
}
