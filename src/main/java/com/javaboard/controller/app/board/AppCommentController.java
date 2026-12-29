package com.javaboard.controller.app.board;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppCreated;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.service.app.AppBoardViews;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentMedia;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.comment.CommentService;
import com.javaboard.service.request.RequestKeys;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Comments under a post for the member app, with the rules of the comment forms ({@link CommentService}). */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}/articles/{id}/comments", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Comments", description = "회원 앱: 댓글 목록·쓰기·수정·삭제")
public class AppCommentController {

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final CommentQueryService comments;
    private final CommentService service;
    private final CommentMedia media;
    private final AppBoardViews views;
    private final CheckedForms forms;
    private final RequestKeys once;

    public AppCommentController(BoardAccess access, ArticleQueryService articles, CommentQueryService comments,
                                CommentService service, CommentMedia media, AppBoardViews views, CheckedForms forms,
                                RequestKeys once) {
        this.media = media;
        this.once = once;
        this.views = views;
        this.forms = forms;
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
        var article = articles.findVisible(board, id, viewerId, permissions.manage());
        return views.comments(comments.of(board, id, article.getAuthorId(), viewerId, permissions.manage(), permissions, page), viewerId);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "댓글 쓰기", description = "content, parentId(답글일 때), secret, videoUrl(게시판이 동영상 링크를 "
            + "받을 때: 유튜브·쇼츠·틱톡(휴대폰 공유의 짧은 주소 포함)·인스타그램 릴스 주소)." + RequestKeys.DOCS)
    public AppCreated write(@PathVariable String code, @PathVariable Long id, @Valid @RequestBody CommentForm form,
                            @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        form.setPhoto(null);
        return written(code, id, form, key, principal, authentication);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "댓글 쓰기(사진과 함께)", description = "multipart: comment(JSON, 댓글 쓰기와 같은 칸)와 photo(사진 "
            + "한 장, 게시판이 댓글 사진을 받을 때). 사진과 동영상 링크는 함께 넣을 수 없습니다. 사진의 위치 정보(GPS)는 지워서 "
            + "저장합니다." + RequestKeys.DOCS)
    public AppCreated writeWithPhoto(@PathVariable String code, @PathVariable Long id,
                                     @RequestPart("comment") CommentForm form,
                                     @RequestPart(value = "photo", required = false) MultipartFile photo,
                                     @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                     Authentication authentication) {
        form.setPhoto(photo);
        return written(code, id, forms.checked(form), key, principal, authentication);
    }

    private AppCreated written(String code, Long id, CommentForm form, String key, DatabaseUserPrincipal principal,
                               Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var permissions = access.permissions(authentication, board);
        media.readShortLinks(board, form);
        return once.once(principal.getUserId(), key, "comment:" + board.getCode() + ":" + id, AppCreated.class, () ->
                new AppCreated(service.write(board, id, principal.getUserId(), form, permissions, permissions.manage())));
    }

    @PutMapping(value = "/{commentId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "댓글 수정", description = "댓글 글쓴이만. content, removePhoto·removeVideo(true면 댓글의 사진·"
            + "동영상 링크를 지움, 없으면 그대로), videoUrl(새 동영상 링크, 댓글 쓰기와 같은 주소. 사진이 있으면 removePhoto와 함께)")
    public void edit(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                     @Valid @RequestBody CommentForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                     Authentication authentication) {
        form.setPhoto(null);
        edited(code, id, commentId, form, principal, authentication);
    }

    @PutMapping(value = "/{commentId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "댓글 수정(사진과 함께)", description = "multipart: comment(JSON, 댓글 수정과 같은 칸)와 photo(새 사진 "
            + "한 장, 게시판이 댓글 사진을 받을 때). 있던 사진은 지우고 새 사진을 넣습니다. 동영상 링크가 있는 댓글이면 removeVideo와 함께 보냅니다")
    public void editWithPhoto(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                              @RequestPart("comment") CommentForm form,
                              @RequestPart(value = "photo", required = false) MultipartFile photo,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        form.setPhoto(photo);
        edited(code, id, commentId, forms.checked(form), principal, authentication);
    }

    private void edited(String code, Long id, Long commentId, CommentForm form, DatabaseUserPrincipal principal,
                        Authentication authentication) {
        var board = access.openReadable(code, authentication);
        media.readShortLinks(board, form);
        service.edit(board, id, commentId, principal.getUserId(), form);
    }

    @DeleteMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "댓글 삭제", description = "댓글 글쓴이나 게시판 관리자")
    public void delete(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        service.delete(board, id, commentId, principal.getUserId(), access.permissions(authentication, board));
    }
}
