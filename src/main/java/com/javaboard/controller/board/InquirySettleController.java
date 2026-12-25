package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.inquiry.InquirySettler;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 답변 완료로 and 답변 대기로 under the comment an answered question was asked again with, for the board's managers (MANAGE on
 * the board; {@link InquirySettler}). Sent in place (site-ui/board.js, {@link ActAnswer}) or, without the script, back to
 * that comment.
 */
@SitePage
public class InquirySettleController {

    private final BoardAccess access;
    private final InquirySettler settler;

    public InquirySettleController(BoardAccess access, InquirySettler settler) {
        this.access = access;
        this.settler = settler;
    }

    @PostMapping("/boards/{code}/{id}/settled")
    public String settle(@PathVariable String code, @PathVariable Long id, @RequestParam Long commentId,
                         @RequestParam boolean settled, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         Authentication authentication) {
        set(code, id, commentId, settled, principal, authentication);
        return "redirect:" + PostLinks.comment(code, id, commentId);
    }

    @PostMapping(value = "/boards/{code}/{id}/settled", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<ActAnswer> settleInPlace(@PathVariable String code, @PathVariable Long id,
                                                   @RequestParam Long commentId, @RequestParam boolean settled,
                                                   @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                   Authentication authentication) {
        return ActAnswer.of(() -> set(code, id, commentId, settled, principal, authentication));
    }

    private String set(String code, Long id, Long commentId, boolean settled, DatabaseUserPrincipal principal,
                       Authentication authentication) {
        var board = access.open(code);
        settler.settle(board, id, commentId, settled, principal.getUserId(), access.permissions(authentication, board).manage());
        return settled ? "답변 완료로 바꿨습니다." : "답변 대기로 바꿨습니다.";
    }
}
