package com.javaboard.service.mcp.tool;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The boards whose list the caller may see on the web, by group: their codes are what the other tools take. One whose
 * posts the caller may not read says so ({@code titles_only}). No query.
 */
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
        return "List the boards you may see, by group. Use a board's code with list_posts, read_post and search_posts. "
                + "A board marked can_post or can_comment takes write_post or write_comment. On a board marked titles_only you may list and search post titles but not read the posts.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object", "properties", Map.of());
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var readable = boards.readable(caller.authentication());
        var post = boards.writable(caller, AclPermission.WRITE);
        var comment = boards.writable(caller, AclPermission.COMMENT);
        var groups = boards.listed(caller.authentication()).stream().map(group -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("group", group.groupName());
            row.put("boards", group.boards().stream().map(board -> {
                var item = new LinkedHashMap<String, Object>();
                item.put("code", board.code());
                item.put("name", board.name());
                item.put("url", caller.link("/boards/" + board.code()));
                if (!readable.contains(board.id())) {
                    item.put("titles_only", true);
                }
                if (post.contains(board.id())) {
                    item.put("can_post", true);
                }
                if (comment.contains(board.id()) && readable.contains(board.id())) {
                    item.put("can_comment", true);
                }
                return item;
            }).toList());
            return row;
        }).toList();
        return new Result(Map.of("groups", List.copyOf(groups)), null);
    }
}
