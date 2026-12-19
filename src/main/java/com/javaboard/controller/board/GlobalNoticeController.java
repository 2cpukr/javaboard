package com.javaboard.controller.board;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.GlobalNoticeService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The post's 전체 공지로 / 전체 공지 해제 button, for administrator accounts ({@link GlobalNoticeService}). */
@Controller
public class GlobalNoticeController {

    private final BoardAccess access;
    private final GlobalNoticeService service;

    public GlobalNoticeController(BoardAccess access, GlobalNoticeService service) {
        this.access = access;
        this.service = service;
    }

    @PostMapping("/boards/{code}/{id}/global-notice")
    public String mark(@PathVariable String code, @PathVariable Long id, @RequestParam boolean notice,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var board = access.open(code);
        service.mark(board, id, principal.getUserId(), notice, BoardPages.isAdministrator(principal));
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }
}
