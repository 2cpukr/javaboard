package com.javaboard.controller.admin.board;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.board.NoticeRequest;
import com.javaboard.dto.board.SecretRequest;
import com.javaboard.dto.board.SiteNoticeRequest;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.notice.ArticleNoticeAdminService;
import com.javaboard.service.board.BoardAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BoardAdminService.MENU)
@RestController
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Boards", description = "게시판 API")
public class BoardNoticeApiController {

    private final ArticleNoticeAdminService notices;

    public BoardNoticeApiController(ArticleNoticeAdminService notices) {
        this.notices = notices;
    }

    @PutMapping(value = "/api/admin/boards/{id}/articles/{articleId}/notice",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시글 공지 지정·해제", description = "첫 글만 공지로 정할 수 있습니다(답글은 409). CSRF 토큰이 필요하고 BOARD_NOTICE_UPDATE로 감사 기록됩니다.")
    public NoticeRequest mark(@PathVariable Long id, @PathVariable Long articleId, @Valid @RequestBody NoticeRequest request) {
        return new NoticeRequest(notices.mark(id, articleId, request.notice()));
    }

    @PutMapping(value = "/api/admin/boards/{id}/articles/{articleId}/siteNotice",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시글 전체 공지 지정·해제", description = "첫 글만 전체 공지로 정할 수 있습니다(답글은 409). 시작을 비우면 바로, 끝을 비우면 내릴 때까지 보입니다(잘못된 일시·끝이 시작보다 앞이면 409). CSRF 토큰이 필요하고 BOARD_NOTICE_UPDATE로 감사 기록됩니다.")
    public SiteNoticeRequest markSiteNotice(@PathVariable Long id, @PathVariable Long articleId,
                                            @Valid @RequestBody SiteNoticeRequest request,
                                            @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        boolean on = notices.markSiteNotice(id, articleId, request.siteNotice(), request.startsAt(), request.endsAt(),
                principal.getUserId());
        return new SiteNoticeRequest(on, request.startsAt(), request.endsAt());
    }

    @PutMapping(value = "/api/admin/boards/{id}/articles/{articleId}/secret",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "게시글 비밀글 지정·해제", description = "게시판의 비밀글 설정과 관계없이 바꿀 수 있습니다. CSRF 토큰이 필요하고 BOARD_SECRET_UPDATE로 감사 기록됩니다.")
    public SecretRequest markSecret(@PathVariable Long id, @PathVariable Long articleId, @Valid @RequestBody SecretRequest request) {
        return new SecretRequest(notices.markSecret(id, articleId, request.secret()));
    }
}
