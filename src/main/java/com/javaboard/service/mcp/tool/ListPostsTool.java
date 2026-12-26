package com.javaboard.service.mcp.tool;

import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.mcp.McpToolException;
import com.javaboard.service.message.BlockedMembers;
import com.javaboard.service.search.SearchQueries;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * One page of a board's list, newest first, as the web shows it (notices on the first page), without the posts of
 * members who keep their writing away from AI apps. Members the reader blocked are not named, as on the web
 * ({@link BlockedMembers}). The same queries as the web list.
 */
@Component
@Order(2)
public class ListPostsTool implements McpTool {

    private final McpBoards boards;
    private final ArticleQueryService articles;
    private final SearchQueries searchQueries;
    private final McpHiddenMembers hidden;
    private final BlockedMembers blockedMembers;
    private final BoardSkins skins;

    public ListPostsTool(McpBoards boards, ArticleQueryService articles, SearchQueries searchQueries,
                         McpHiddenMembers hidden, BlockedMembers blockedMembers, BoardSkins skins) {
        this.boards = boards;
        this.articles = articles;
        this.searchQueries = searchQueries;
        this.hidden = hidden;
        this.blockedMembers = blockedMembers;
        this.skins = skins;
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
        var board = opened.board();
        if (!opened.permissions().list()) {
            throw new McpToolException("이 게시판의 목록을 볼 권한이 없습니다.");
        }
        if (board.getListScope() == ListScope.OWN && !caller.member()) {
            throw new McpToolException("로그인한 회원만 자기 글 목록을 볼 수 있는 게시판입니다.");
        }
        int page = (int) arguments.number("page", 1, 1000, 1);
        var list = articles.list(board, page, searchQueries.board(null, null).search(), caller.userId(),
                opened.permissions().manage());
        var blocked = blockedMembers.keysOf(caller.userId());
        boolean titleIsPost = !skins.of(board.getSkin()).postPages();
        var seen = new HashSet<Long>(); // a notice above the posts is also among them: told once
        var rows = Stream.concat(list.notices().stream(), list.rows().stream())
                .filter(row -> seen.add(row.id()) && !hidden.hiddenKey(row.authorKey()))
                .map(row -> {
                    boolean covered = BlockedMembers.hides(blocked, row.authorKey());
                    var item = new LinkedHashMap<String, Object>();
                    item.put("id", row.id());
                    item.put("title", row.secret() && !row.mine() ? SecretAccess.HIDDEN_ARTICLE
                            : covered && titleIsPost ? BlockedMembers.POST : row.title());
                    item.put("author", covered ? BlockedMembers.NAME : row.author());
                    item.put("date", row.date());
                    item.put("comments", row.comments());
                    if (row.notice()) {
                        item.put("notice", true);
                    }
                    item.put("url", caller.link(PostLinks.post(board.getCode(), row.id())));
                    return item;
                }).toList();
        var content = new LinkedHashMap<String, Object>();
        content.put("board", board.getCode());
        content.put("page", list.navigation().current());
        content.put("pages", list.navigation().total());
        content.put("posts", rows);
        return new Result(content, board.getId());
    }
}
