package com.javaboard.service.mcp.tool;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.mcp.McpArguments;
import com.javaboard.service.mcp.McpBoards;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpTool;
import com.javaboard.service.mcp.McpToolException;
import com.javaboard.service.request.CheckedForms;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A new post under the member's name, published at once (user decision 2026-12-27), by the web's rules: WRITE on the
 * board, the post form's checks, the site's writing limits. Text only: no files, never a notice. On a board where
 * writing takes points it refuses, as reading does, and so it does a value that takes them (a question's reward): an AI
 * app does not spend the member's points.
 */
@Component
@Order(20)
public class WritePostTool implements McpTool {

    private final McpBoards boards;
    private final BoardSkins skins;
    private final SkinFields skinFields;
    private final BoardCategories categories;
    private final CheckedForms forms;
    private final ArticleService articles;
    private final McpWriting writing;

    public WritePostTool(McpBoards boards, BoardSkins skins, SkinFields skinFields, BoardCategories categories,
                         CheckedForms forms, ArticleService articles, McpWriting writing) {
        this.boards = boards;
        this.skins = skins;
        this.skinFields = skinFields;
        this.categories = categories;
        this.forms = forms;
        this.articles = articles;
        this.writing = writing;
    }

    @Override
    public String name() {
        return "write_post";
    }

    @Override
    public String title() {
        return "글쓰기";
    }

    @Override
    public String description() {
        return "Publish a new post at once under the member's name, on a board marked can_post in list_boards. Use it only "
                + "when the member asked for this post and has seen its text. Plain text, no files. It cannot be edited or "
                + "deleted here: the member does that on the site. When the board needs more values (a category, a price) "
                + "the refusal lists them: ask the member, then send them in fields.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "board", Map.of("type", "string", "description", "Board code"),
                        "title", Map.of("type", "string", "maxLength", 200, "description", "Title, one line"),
                        "text", Map.of("type", "string", "description", "The post's text (plain text, lines kept)"),
                        "secret", Map.of("type", "boolean", "description",
                                "Only the member and the board's managers may read it (where the board lets authors choose)"),
                        "fields", Map.of("type", "object", "additionalProperties", Map.of("type", "string"),
                                "description", "Values the board asks for, by name"),
                        McpWriting.REQUEST_ID, McpWriting.REQUEST_ID_SCHEMA),
                "required", List.of("board", "title", "text"));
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
        var board = skins.requirePostForm(opened.board());
        BoardAccess.require(opened.permissions().write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        writing.requireFree(board.getId(), BoardPointRules::write);
        var form = new ArticleForm(arguments.requiredText("title"), arguments.requiredText("text"), false);
        form.setSecret(arguments.flag("secret"));
        form.setExtras(withoutPoints(board, arguments.texts("fields")));
        forms.checked(form);
        try {
            var id = writing.write(caller, arguments, "mcp-article:" + board.getCode(),
                    () -> articles.write(board, caller.userId(), form, opened.permissions()),
                    article -> article, article -> PostLinks.post(board.getCode(), article), "글: " + form.getTitle());
            var answer = new LinkedHashMap<String, Object>();
            answer.put("board", board.getCode());
            answer.put("id", id);
            answer.put("url", caller.link(PostLinks.post(board.getCode(), id)));
            return new Result(answer, board.getId());
        } catch (BusinessException refused) {
            if (refused.getField() != null && refused.getField().startsWith("extras")) {
                throw new McpToolException(refused.getMessage() + " fields: " + needed(board));
            }
            throw refused;
        }
    }

    /** The values sent, refused when one of them takes the member's points ({@link BoardSkin#pointFields()}). */
    private Map<String, String> withoutPoints(Board board, Map<String, String> fields) {
        var takesPoints = skins.of(board.getSkin()).pointFields();
        if (fields.entrySet().stream().anyMatch(field -> takesPoints.contains(field.getKey()) && !field.getValue().isBlank())) {
            throw new McpToolException("AI가 회원의 포인트를 걸 수는 없습니다. " + String.join(", ", takesPoints)
                    + " 없이 올리거나, 회원이 사이트에서 직접 써 주세요.");
        }
        return fields;
    }

    /** The values the board takes with a new post, for the refusal: name, what it is, and what it may be. */
    private List<String> needed(Board board) {
        var lines = new ArrayList<String>();
        categories.field(board).ifPresent(field -> lines.add(line(field.name(), field.label(), field.required(), field.choices())));
        var takesPoints = skins.of(board.getSkin()).pointFields();
        skinFields.of(board, true).stream().filter(field -> !takesPoints.contains(field.name())).forEach(field -> lines.add(line(field.name(),
                field.label() + " " + field.kind(), field.required(), field.choices())));
        return lines;
    }

    private static String line(String name, String label, boolean required, List<String> choices) {
        return name + " (" + label + (required ? ", 필수" : "") + (choices.isEmpty() ? "" : ": " + String.join(" | ", choices)) + ")";
    }
}
