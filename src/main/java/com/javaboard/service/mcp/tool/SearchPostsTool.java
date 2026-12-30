package com.javaboard.service.mcp.tool;

import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.ListChoice;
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
import com.javaboard.service.post.PostLister;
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
 * On one board whose list the caller may see but whose posts they may not read, only the titles are searched, like the
 * board's own search on the web ({@link PostLister}).
 */
@Component
@Order(3)
public class SearchPostsTool implements McpTool {

    private final McpBoards boards;
    private final SiteSearchService search;
    private final SearchQueries searchQueries;
    private final McpHiddenMembers hidden;
    private final PostLister lister;
    private final McpPostRows rows;

    public SearchPostsTool(McpBoards boards, SiteSearchService search,
                           SearchQueries searchQueries, McpHiddenMembers hidden,
                           PostLister lister, McpPostRows rows) {
        this.boards = boards;
        this.search = search;
        this.searchQueries = searchQueries;
        this.hidden = hidden;
        this.lister = lister;
        this.rows = rows;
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
        var opened = code == null ? null : boards.open(code, caller.authentication());
        if (opened != null && !opened.permissions().read()) {
            return titles(caller, opened, arguments);
        }
        Long boardId = opened == null ? null : opened.board().getId();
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

    /** The titles of a board whose posts the caller may not read, newest first. */
    private Result titles(McpCaller caller, McpBoards.Opened opened, McpArguments arguments) {
        McpPostRows.requireList(opened, caller);
        var board = opened.board();
        var checked = searchQueries.board(ArticleSearch.Field.TITLE, arguments.requiredText("query"));
        if (checked.refusal() != null) {
            throw new McpToolException(checked.refusal());
        }
        ArticleListView list;
        try {
            list = lister.list(board, opened.permissions(), (int) arguments.number("page", 1, 50, 1), checked, null, false,
                    ListChoice.NONE, caller.userId()).list();
        } catch (SearchBusyException busy) {
            throw new McpToolException(busy.getMessage());
        }
        var content = new LinkedHashMap<String, Object>();
        content.put("query", checked.search().query());
        content.put("titles_only", true);
        content.put("total", list.total());
        content.put("page", list.navigation().current());
        content.put("pages", list.navigation().total());
        content.put("results", rows.of(caller, board, list));
        return new Result(content, board.getId());
    }

    private SiteSearchView find(McpCaller caller, SiteSearch searched, int page, Long boardId) {
        try {
            return search.search(caller.authentication(), searched, page, id -> boardId == null ? boards.open(id) : id == boardId);
        } catch (SearchBusyException busy) {
            throw new McpToolException(busy.getMessage());
        }
    }
}
