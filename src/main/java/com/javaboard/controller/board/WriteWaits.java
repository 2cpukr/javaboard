package com.javaboard.controller.board;

import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.posting.PostingKind;
import com.javaboard.service.posting.PostingLimits;
import com.javaboard.service.posting.PostingWait;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Tells a member who may not write yet ({@link PostingLimits}) before they write, not after (user request 2026-12-27):
 * the comment box and the 한줄 box are closed until then (templates reach it as {@code @writeWaits}), and the post form
 * does not open.
 */
@Component("writeWaits")
public class WriteWaits {

    private final PostingLimits limits;

    public WriteWaits(PostingLimits limits) {
        this.limits = limits;
    }

    /** Until when the signed-in member may not comment here; {@code null} when they may, and for visitors. */
    public PostingWait comment(BoardPermissions permissions) {
        return signedIn().flatMap(id -> limits.waiting(PostingKind.COMMENT, id, permissions.manage())).orElse(null);
    }

    /** The same for a post (a line of a 한줄 board). */
    public PostingWait post(BoardPermissions permissions) {
        return signedIn().flatMap(id -> limits.waiting(PostingKind.ARTICLE, id, permissions.manage())).orElse(null);
    }

    /** Refuses to open the form of a new post or an answer (429) while the member may not send it. */
    public void requirePostOpen(BoardPermissions permissions) {
        var wait = post(permissions);
        if (wait != null) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, wait.message());
        }
    }

    private static Optional<Long> signedIn() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? Optional.of(principal.getUserId()) : Optional.empty();
    }
}
