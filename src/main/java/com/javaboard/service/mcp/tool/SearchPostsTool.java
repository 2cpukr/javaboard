package com.javaboard.service.mcp.tool;

import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.dto.search.SiteSearchView;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.mcp.McpToolException;
import com.javaboard.service.search.SearchQueries;
import com.javaboard.service.search.SiteSearchService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The site search on the boards the AI app may read: the same rules (word length, banned words), counts and caches as
 * the web search, newest or best match first, without the posts of members who keep their writing away from AI apps.
 */
@Component
@Order(3)
public class SearchPostsTool implements McpTool {

    private final McpBoards boards;
    private final SiteSearchService search;
    private final SearchQueries searchQueries;
    private final McpHiddenMembers hidden;

    public SearchPostsTool(McpBoards boards, SiteSearchService search,
                           SearchQueries searchQueries, McpHiddenMembers hidden) {
        this.boards = boards;
        this.search = search;
        this.searchQueries = searchQueries;
        this.hidden = hidden;
    }

    @Override
    public String name() {
        return "search_posts";
    }

    @Override
    public String title() {
        return "글 검색";
    }

    @Override
    public String description() {
        return "Search posts (title, text and comments) on the boards you may read. Every word must be found. "
                + "Results are 20 a page with a short snippet; read a post with read_post.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "query", Map.of("type", "string", "description", "Words to find"),
                        "board", Map.of("type", "string", "description", "Board code to search only that board"),
                        "sort", Map.of("type", "string", "enum", List.of("relevance", "recent"), "description",
                                "Best match first (default) or newest first"),
                        "page", Map.of("type", "integer", "minimum", 1, "maximum", 50, "description", "Page, from 1")),
                "required", List.of("query"));
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var code = arguments.text("board");
        Long boardId = code == null ? null : boards.open(code, caller.authentication()).board().getId();
        var sort = "recent".equals(arguments.text("sort")) ? SiteSearch.Sort.RECENT : SiteSearch.Sort.RELEVANCE;
        var checked = searchQueries.site(arguments.requiredText("query"), boardId, sort);
        if (checked.refusal() != null) {
            throw new McpToolException(checked.refusal());
        }
        int page = (int) arguments.number("page", 1, 50, 1);
        var found = find(caller, checked.search(), page, boardId);
        var results = found.results().stream().filter(result -> !hidden.hiddenKey(result.authorKey())).map(result -> {
            var item = new LinkedHashMap<String, Object>();
            item.put("board", result.boardCode());
            item.put("id", result.id());
            item.put("title", McpTexts.joined(result.title()));
            item.put("snippet", McpTexts.joined(result.snippet()));
            item.put("author", result.author());
            item.put("date", result.date());
            item.put("comments", result.comments());
            item.put("url", caller.link(PostLinks.post(result.boardCode(), result.id())));
            return item;
        }).toList();
        var content = new LinkedHashMap<String, Object>();
        content.put("query", checked.search().query());
        content.put("total", found.totalLabel());
        content.put("page", found.navigation().current());
        content.put("pages", found.navigation().total());
        content.put("results", results);
        return new Result(content, boardId);
    }

    private SiteSearchView find(McpCaller caller, SiteSearch searched, int page, Long boardId) {
        try {
            return search.search(caller.authentication(), searched, page, id -> boardId == null ? boards.open(id) : id == boardId);
        } catch (SearchBusyException busy) {
            throw new McpToolException(busy.getMessage());
        }
    }
}
