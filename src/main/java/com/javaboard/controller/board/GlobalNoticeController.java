package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.notice.GlobalNoticeService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The post's 그룹·전체 공지 form (scope GROUP or SITE and a period; blank for neither), for the board group's managers and
 * administrator accounts ({@link GlobalNoticeService}).
 */
@Controller
@SitePage
public class GlobalNoticeController {

    private final BoardAccess access;
    private final GlobalNoticeService service;

    public GlobalNoticeController(BoardAccess access, GlobalNoticeService service) {
        this.access = access;
        this.service = service;
    }

    @PostMapping("/boards/{code}/{id}/global-notice")
    public String mark(@PathVariable String code, @PathVariable Long id, @RequestParam(required = false) NoticeScope scope,
                       @RequestParam(required = false) String startsAt, @RequestParam(required = false) String endsAt,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        service.mark(board, id, principal.getUserId(), scope, startsAt, endsAt, access.noticeScopes(authentication, board));
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }
}
