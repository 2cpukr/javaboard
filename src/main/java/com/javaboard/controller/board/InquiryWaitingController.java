package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.inquiry.InquiryWaiting;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Set;

/**
 * A 1:1 문의 board's questions waiting for an answer, for its managers (MANAGE on the board; signed in,
 * SecurityConfig): {@code board/inquiry-waiting}, reached from the 답변 대기 link above the board's list. Other
 * skins' boards have no such page (404).
 */
@SitePage
public class InquiryWaitingController {

    static final String SKIN = "inquiry";

    private final BoardAccess access;
    private final InquiryWaiting waiting;

    public InquiryWaitingController(BoardAccess access, InquiryWaiting waiting) {
        this.access = access;
        this.waiting = waiting;
    }

    @GetMapping("/boards/{code}/waiting")
    public String list(@PathVariable String code, @RequestParam(defaultValue = "1") int page,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       Model model) {
        var board = access.open(code);
        if (!SKIN.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        BoardAccess.require(access.permissions(authentication, board).manage(), "게시판 관리자만 볼 수 있습니다.");
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("list", waiting.page(board, page, principal.getUserId()));
        model.addAttribute("answered", Set.of());
        return "board/inquiry-waiting";
    }
}
