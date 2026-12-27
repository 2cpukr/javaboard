package com.javaboard.controller.app.board;

import com.javaboard.dto.app.AppCreated;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.skin.OneLinePosts;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Writing and changing a line on a 한줄 board in the app, with the web's rules (OneLineController).
 * Boards of other skins answer 404.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Board skins", description = "회원 앱: 한줄 게시판")
public class AppOneLineController {

    @Schema(description = "한 줄")
    public record LineRequest(String text) {
    }

    private final BoardAccess access;
    private final OneLinePosts lines;
    private final ArticleService articles;
    private final RequestKeys once;

    public AppOneLineController(BoardAccess access, OneLinePosts lines, ArticleService articles, RequestKeys once) {
        this.access = access;
        this.lines = lines;
        this.articles = articles;
        this.once = once;
    }

    @PostMapping(value = "/lines", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "한줄 게시판: 한 줄 쓰기", description = "text 한 줄이 글 제목이자 본문(웹 목록의 입력 칸과 같은 규칙, 거부는 409와 문구). "
            + "한줄 스킨이 아닌 게시판은 404. 지우기는 글 지우기(DELETE .../articles/{id})." + RequestKeys.DOCS)
    public AppCreated writeLine(@PathVariable String code, @RequestBody LineRequest request,
                                @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = lines.lineBoard(access.open(code));
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        var form = lines.form(request.text());
        return once.once(principal.getUserId(), key, "article:" + board.getCode(), AppCreated.class, () ->
                new AppCreated(articles.write(board, principal.getUserId(), form, permissions)));
    }

    @PutMapping(value = "/lines/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "한줄 게시판: 내 줄 고치기")
    public void editLine(@PathVariable String code, @PathVariable Long id, @RequestBody LineRequest request,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = lines.lineBoard(access.openReadable(code, authentication));
        articles.edit(board, id, principal.getUserId(), lines.form(request.text()),
                access.permissions(authentication, board));
    }
}
