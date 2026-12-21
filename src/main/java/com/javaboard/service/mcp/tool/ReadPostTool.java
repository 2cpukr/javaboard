package com.javaboard.service.mcp.tool;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CommentView;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.mcp.McpToolException;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One post as text with its first comments, under the web's reading rules ({@link ArticleReading}: permission,
 * secret and closed posts, points for reading). Only the text: no files or pictures (their addresses stay on the
 * site), the text cut at {@code mcp.content_max_chars}, at most {@code mcp.comment_max} comments, none read when the
 * post has none. A post of a member who keeps their writing away from AI apps is refused; such a member's comments come
 * without text. AI reads are not counted as views. About 4 queries: the board, the post, its author, its comments.
 */
@Component
@Order(4)
public class ReadPostTool implements McpTool {

    /** The furthest part or comment page an app may ask for. */
    static final int MAX_PAGE = 1000;
    static final String HIDDEN = "작성자가 AI에 공개하지 않은 글입니다.";
    static final String HIDDEN_COMMENT = "AI 제외 댓글";

    private final McpBoards boards;
    private final ArticleReading reading;
    private final CommentQueryService comments;
    private final MemberDisplayNames names;
    private final SkinFields skinFields;
    private final DisplayTime displayTime;
    private final McpSettings settings;
    private final McpHiddenMembers hidden;

    public ReadPostTool(McpBoards boards, ArticleReading reading, CommentQueryService comments, MemberDisplayNames names,
                        SkinFields skinFields, DisplayTime displayTime, McpSettings settings, McpHiddenMembers hidden) {
        this.boards = boards;
        this.reading = reading;
        this.comments = comments;
        this.names = names;
        this.skinFields = skinFields;
        this.displayTime = displayTime;
        this.settings = settings;
        this.hidden = hidden;
    }

    @Override
    public String name() {
        return "read_post";
    }

    @Override
    public String title() {
        return "글 읽기";
    }

    @Override
    public String description() {
        return "Read one post's text and its comments. Long text comes in parts (part, parts) and comments in pages "
                + "(comment_page, more_comments): call again with the next part or comment_page to read on.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "board", Map.of("type", "string", "description", "Board code"),
                        "id", Map.of("type", "integer", "minimum", 1, "description", "Post id from list_posts or search_posts"),
                        "part", Map.of("type", "integer", "minimum", 1, "maximum", MAX_PAGE,
                                "description", "Part of a long text, from 1 (default 1)"),
                        "comment_page", Map.of("type", "integer", "minimum", 1, "maximum", MAX_PAGE,
                                "description", "Page of comments, from 1 (default 1; left out with part 2 or later: no comments)")),
                "required", List.of("board", "id"));
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var opened = boards.open(arguments.requiredText("board"), caller.authentication());
        var board = opened.board();
        var permissions = opened.permissions();
        long id = arguments.number("id", 1, Long.MAX_VALUE, 0);
        if (id == 0) {
            throw new McpToolException("id가 필요합니다.");
        }
        Article article;
        try {
            article = reading.open(board, id, caller.userId(), false, permissions);
        } catch (BusinessException refused) {
            throw new McpToolException(refused.getMessage());
        }
        if (hidden.hidden(article.getAuthorId()) && !article.isWrittenBy(caller.userId())) {
            throw new McpToolException(HIDDEN);
        }
        var author = ArticleQueryService.author(skinFields, board, article,
                names.authors(Collections.singleton(article.getAuthorId())));
        int part = (int) arguments.number("part", 1, MAX_PAGE, 1);
        var text = McpTexts.part(article.getContent(), settings.contentMaxChars(), part);
        if (part > text.parts()) {
            throw new McpToolException("이 글은 " + text.parts() + "부분까지 있습니다.");
        }
        var content = new LinkedHashMap<String, Object>();
        content.put("board", board.getCode());
        content.put("id", article.getId());
        content.put("title", article.getTitle());
        content.put("author", author.name());
        content.put("date", displayTime.format(article.getCreatedAt()));
        content.put("text", text.text());
        if (text.parts() > 1) {
            content.put("part", part);
            content.put("parts", text.parts());
        }
        boolean askedComments = arguments.has("comment_page");
        if (part == 1 || askedComments) {
            int commentPage = (int) arguments.number("comment_page", 1, MAX_PAGE, 1);
            comments(caller, board, article, permissions, commentPage, content);
        }
        content.put("url", caller.link(PostLinks.post(board.getCode(), article.getId())));
        return new Result(content, board.getId());
    }

    /**
     * Comment page {@code page}: {@code mcp.comment_max} visible comments (replies under their comment) at a time,
     * read from the web's comment pages in order until there are enough, so a later page reads a few more of them.
     */
    private void comments(McpCaller caller, Board board, Article article, BoardPermissions permissions, int page,
                          Map<String, Object> content) {
        int max = settings.commentMax();
        if (max == 0 || article.getCommentCount() == 0) {
            content.put("comments", List.of());
            return;
        }
        long wanted = (long) page * max + 1;
        var shown = new ArrayList<CommentView>();
        for (int webPage = 1; ; webPage++) {
            var read = comments.of(board, article.getId(), caller.userId(), permissions.manage(), permissions, webPage);
            read.items().stream().filter(comment -> !comment.deleted() && !comment.hidden()).forEach(shown::add);
            if (shown.size() >= wanted || webPage >= read.pages().total()) {
                break;
            }
        }
        int from = (int) Math.min(shown.size(), (long) (page - 1) * max);
        int to = Math.min(shown.size(), from + max);
        content.put("comments", shown.subList(from, to).stream().map(comment -> {
            var item = new LinkedHashMap<String, Object>();
            item.put("author", comment.author());
            item.put("date", comment.writtenAt());
            if (comment.reply()) {
                item.put("reply", true);
            }
            item.put("text", hidden.hiddenKey(comment.authorKey()) && !comment.mine() ? HIDDEN_COMMENT
                    : McpTexts.cut(comment.content(), settings.contentMaxChars()));
            return (Map<String, Object>) item;
        }).toList());
        content.put("comment_page", page);
        if (shown.size() > to) {
            content.put("more_comments", true);
        }
    }
}
