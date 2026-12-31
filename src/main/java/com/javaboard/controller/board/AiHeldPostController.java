package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.report.AiHeldComments;
import com.javaboard.service.report.AiHeldPosts;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/** "광고가 아닙니다" on the author's own post or comment that the AI closed as secret ({@link AiHeldPosts}, {@link AiHeldComments}). */
@SitePage
public class AiHeldPostController {

    private final BoardAccess access;
    private final AiHeldPosts held;
    private final AiHeldComments heldComments;

    public AiHeldPostController(BoardAccess access, AiHeldPosts held, AiHeldComments heldComments) {
        this.heldComments = heldComments;
        this.access = access;
        this.held = held;
    }

    @PostMapping("/boards/{code}/{id}/not-ad")
    public String object(@PathVariable String code, @PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var board = access.open(code);
        held.object(board, id, principal.getUserId());
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }

    @PostMapping("/boards/{code}/{id}/comments/{commentId}/not-ad")
    public String objectComment(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        heldComments.object(access.open(code), id, commentId, principal.getUserId());
        return "redirect:" + PostLinks.comment(code, id, commentId);
    }
}
