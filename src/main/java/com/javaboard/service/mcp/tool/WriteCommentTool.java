package com.javaboard.service.mcp.tool;

import com.javaboard.dto.board.CommentForm;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentService;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.request.CheckedForms;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * A new comment (or a reply to one) under the member's name, published at once, by the web's rules and with the limits
 * of {@link WritePostTool}. Text only: no photo or video link.
 */
@Component
@Order(21)
public class WriteCommentTool implements McpTool {

    private final McpBoards boards;
    private final CheckedForms forms;
    private final CommentService comments;
    private final McpWriting writing;

    public WriteCommentTool(McpBoards boards, CheckedForms forms, CommentService comments, McpWriting writing) {
        this.boards = boards;
        this.forms = forms;
        this.comments = comments;
        this.writing = writing;
    }

    @Override
    public String name() {
        return "write_comment";
    }

    @Override
    public String title() {
        return "댓글 쓰기";
    }

    @Override
    public String description() {
        return "Publish a comment on a post at once under the member's name, on a board marked can_comment in list_boards. "
                + "Use it only when the member asked for this comment and has seen its text. Plain text. It cannot be "
                + "edited or deleted here: the member does that on the site.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "board", Map.of("type", "string", "description", "Board code"),
                        "id", Map.of("type", "integer", "minimum", 1, "description", "Post id"),
                        "text", Map.of("type", "string", "description", "The comment's text (plain text)"),
                        "reply_to", Map.of("type", "integer", "minimum", 1, "description",
                                "Id of the comment to answer (from read_post); left out: a comment on the post"),
                        "secret", Map.of("type", "boolean", "description", "Secret comment (where the board lets authors choose)"),
                        McpWriting.REQUEST_ID, McpWriting.REQUEST_ID_SCHEMA),
                "required", List.of("board", "id", "text"));
    }

    @Override
    public boolean membersOnly() {
        return true;
    }

    @Override
    public boolean writes() {
        return true;
    }

    @Override
    public Result call(McpCaller caller, McpArguments arguments) {
        var opened = boards.writable(arguments.requiredText("board"), caller);
        var board = opened.board();
        BoardAccess.require(opened.permissions().read(), "이 게시판의 글을 볼 권한이 없습니다.");
        BoardAccess.require(opened.permissions().comment(), "이 게시판에 댓글을 쓸 권한이 없습니다.");
        writing.requireFree(board.getId(), BoardPointRules::comment);
        long article = arguments.requiredNumber("id", 1, Long.MAX_VALUE);
        var form = new CommentForm();
        form.setContent(arguments.requiredText("text"));
        form.setSecret(arguments.flag("secret"));
        if (arguments.has("reply_to")) {
            form.setParentId(arguments.number("reply_to", 1, Long.MAX_VALUE, 0));
        }
        forms.checked(form);
        var id = writing.write(caller, arguments, "mcp-comment:" + board.getCode() + ":" + article,
                () -> comments.write(board, article, caller.userId(), form, opened.permissions(), opened.permissions().manage()),
                comment -> article, comment -> PostLinks.comment(board.getCode(), article, comment), "댓글: " + form.getContent());
        return new Result(Map.of("board", board.getCode(), "post", article, "comment", id, "url", caller.link(PostLinks.comment(board.getCode(), article, id))), board.getId());
    }
}
