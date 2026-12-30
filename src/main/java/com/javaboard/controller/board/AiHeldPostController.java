package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.report.AiHeldPosts;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/** "광고가 아닙니다" on the author's own post that the AI closed as secret ({@link AiHeldPosts}). */
@SitePage
public class AiHeldPostController {

    private final BoardAccess access;
    private final AiHeldPosts held;

    public AiHeldPostController(BoardAccess access, AiHeldPosts held) {
        this.access = access;
        this.held = held;
    }

    @PostMapping("/boards/{code}/{id}/not-ad")
    public String object(@PathVariable String code, @PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var board = access.open(code);
        held.object(board, id, principal.getUserId());
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }
}
