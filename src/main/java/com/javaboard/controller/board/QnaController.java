package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.qna.QnaAnswerService;
import com.javaboard.dto.board.PostLinks;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * A Q&A question's author chooses an answer ({@code POST /boards/<code>/<id>/answer}, the 채택 button under a
 * comment) and lands on it; a refusal shows above the comments ({@code commentError}).
 */
@SitePage
public class QnaController {

    private final BoardAccess access;
    private final QnaAnswerService answers;

    public QnaController(BoardAccess access, QnaAnswerService answers) {
        this.access = access;
        this.answers = answers;
    }

    @PostMapping("/boards/{code}/{id}/answer")
    public String choose(@PathVariable String code, @PathVariable Long id, @RequestParam Long commentId,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes redirect) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var post = "redirect:/boards/" + board.getCode() + "/" + id;
        try {
            answers.choose(board, id, commentId, principal.getUserId());
        } catch (BusinessException e) {
            if (!FormErrors.shownOnForm(e)) {
                throw e;
            }
            redirect.addFlashAttribute("commentError", e.getMessage());
            return post + "#comments";
        }
        return "redirect:" + PostLinks.comment(board.getCode(), id, commentId);
    }
}
