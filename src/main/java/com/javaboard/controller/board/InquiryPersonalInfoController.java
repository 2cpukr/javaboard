package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.inquiry.InquiryPersonalInfo;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

/**
 * "개인정보 보기" of a 상담 문의 for the board's managers: the name and contact its page shows hidden in part, whole
 * (site-ui/board.js puts them in place). A POST, since each sight is recorded.
 */
@SitePage
public class InquiryPersonalInfoController {

    /** The values ({@link InquiryPersonalInfo.Whole}), or why they are refused ({@code error}). */
    public record Answer(List<String> values, String author, String error) {
    }

    private final BoardAccess access;
    private final InquiryPersonalInfo personal;

    public InquiryPersonalInfoController(BoardAccess access, InquiryPersonalInfo personal) {
        this.access = access;
        this.personal = personal;
    }

    @PostMapping(value = "/boards/{code}/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Answer> show(@PathVariable String code, @PathVariable Long id,
                                       @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                       Authentication authentication) {
        try {
            var board = access.open(code);
            BoardAccess.require(access.permissions(authentication, board).manage(), "게시판 관리자만 볼 수 있습니다.");
            var whole = personal.view(board, id, BoardPages.userId(principal));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(new Answer(whole.values(), whole.author(), null));
        } catch (BusinessException e) {
            return ResponseEntity.status(e.getStatus()).body(new Answer(null, null, e.getMessage()));
        }
    }
}
