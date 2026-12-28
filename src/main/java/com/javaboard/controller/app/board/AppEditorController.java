package com.javaboard.controller.app.board;

import com.javaboard.dto.app.AppEditorView;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.text.WriteTemplates;
import com.javaboard.service.editor.EditorContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The web editor for the app's post form: the tools the site allows and the document to start from, so editing a post
 * keeps its pictures and formatting. The document of a post goes to its author only, as on the web's edit page.
 */
@RestController
@Tag(name = "App - Editor", description = "회원 앱: 웹편집기로 글쓰기")
public class AppEditorController {

    /** Needs a signed-in member although it is a read under the boards (see SecurityConfig). */
    public static final String PATH = "/api/v1/boards/{code}/editor";

    private final BoardAccess access;
    private final BoardSkins skins;
    private final ArticleQueryService articles;
    private final ArticleService service;
    private final EditorContentService editor;

    public AppEditorController(BoardAccess access, BoardSkins skins, ArticleQueryService articles, ArticleService service,
                               EditorContentService editor) {
        this.access = access;
        this.skins = skins;
        this.articles = articles;
        this.service = service;
        this.editor = editor;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "편집기 값", description = "article: 고칠 글 번호(글쓴이만, 아니면 403). 비우면 새 글(글쓰기 양식으로 시작)")
    public AppEditorView form(@PathVariable String code, @RequestParam(required = false) Long article,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        if (article == null) {
            var board = skins.requirePostForm(access.open(code));
            var permissions = access.permissions(authentication, board);
            BoardAccess.require(permissions.write() || permissions.reply(), "이 게시판에 글을 쓸 권한이 없습니다.");
            return AppEditorView.of(editor.form(board, null, new ArticleForm("", WriteTemplates.startingContent(board), false)));
        }
        var board = skins.requirePostForm(access.openReadable(code, authentication));
        var post = articles.find(board, article);
        service.requireEditable(board, post, principal.getUserId(), access.permissions(authentication, board).manage());
        return AppEditorView.of(editor.form(board, article, new ArticleForm(post.getTitle(), post.getContent(), false)));
    }
}
