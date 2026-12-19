package com.javaboard.controller.app;

import com.javaboard.dto.app.AppCreated;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.service.app.AppBoardViews;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.CommentQueryService;
import com.javaboard.service.board.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Comments under a post for the member app, with the rules of the comment forms ({@link CommentService}). */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}/articles/{id}/comments", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Comments", description = "회원 앱: 댓글 목록·쓰기·수정·삭제")
public class AppCommentController {

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final CommentQueryService comments;
    private final CommentService service;
    private final AppBoardViews views;

    public AppCommentController(BoardAccess access, ArticleQueryService articles, CommentQueryService comments,
                                CommentService service, AppBoardViews views) {
        this.views = views;
        this.access = access;
        this.articles = articles;
        this.comments = comments;
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "댓글 목록", description = "보여 주는 순서대로 한 페이지(page, 1부터): 댓글(관리자 설정 "
            + "comment.page_size개)과 그 답글. pages.current·pages.total로 다음 페이지를 압니다. 볼 수 없는 비밀 댓글은 "
            + "hidden=true이고 내용이 없습니다")
    public ArticleComments list(@PathVariable String code, @PathVariable Long id,
                                @RequestParam(defaultValue = "1") int page,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var permissions = access.permissions(authentication, board);
        var viewerId = principal == null ? null : principal.getUserId();
        articles.findVisible(board, id, viewerId, permissions.manage());
        return views.comments(comments.of(board, id, viewerId, permissions.manage(), permissions, page), viewerId);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "댓글 쓰기", description = "content, parentId(답글일 때), secret")
    public AppCreated write(@PathVariable String code, @PathVariable Long id, @Valid @RequestBody CommentForm form,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var permissions = access.permissions(authentication, board);
        return new AppCreated(service.write(board, id, principal.getUserId(), form, permissions, permissions.manage()));
    }

    @PutMapping(value = "/{commentId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "댓글 수정", description = "쓴 사람만")
    public void edit(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                     @Valid @RequestBody CommentForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                     Authentication authentication) {
        var board = access.openReadable(code, authentication);
        service.edit(board, id, commentId, principal.getUserId(), form);
    }

    @DeleteMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "댓글 삭제", description = "쓴 사람이나 게시판 관리자")
    public void delete(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        service.delete(board, id, commentId, principal.getUserId(), access.permissions(authentication, board));
    }
}
