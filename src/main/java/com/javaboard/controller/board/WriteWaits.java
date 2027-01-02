package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.SignedInMember;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.WritePoints;
import com.javaboard.service.posting.PostingKind;
import com.javaboard.service.posting.PostingLimits;
import com.javaboard.service.posting.PostingWait;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Tells a member who may not write yet ({@link PostingLimits}) or cannot pay for the post ({@link WritePoints}) before they write, not after (user request 2026-12-27):
 * the comment box and the 한줄 box are closed until then (templates reach it as {@code @writeWaits}), and the post form
 * does not open.
 */
@Component("writeWaits")
public class WriteWaits {

    private final PostingLimits limits;
    private final WritePoints points;
    private final BoardAccess access;

    public WriteWaits(PostingLimits limits, WritePoints points, BoardAccess access) {
        this.access = access;
        this.points = points;
        this.limits = limits;
    }

    /** Until when the signed-in member may not comment here; {@code null} when they may, and for visitors. */
    public PostingWait comment(BoardPermissions permissions) {
        return SignedInMember.id().flatMap(id -> limits.waiting(PostingKind.COMMENT, id, permissions.manage())).orElse(null);
    }

    /** The same for a line of a 한줄 board, as a post's (the board is kept in memory, so its code is enough). */
    public PostingWait line(String code, BoardPermissions permissions) {
        return post(access.open(code), permissions);
    }

    /** The same for a new post or an answer, also while they cannot pay for it. */
    public PostingWait post(Board board, BoardPermissions permissions) {
        return post(board, permissions, null);
    }

    /** @param startedFrom the post put up again, {@code null} for a new one */
    PostingWait post(Board board, BoardPermissions permissions, Long startedFrom) {
        var wait = limit(permissions);
        return wait != null ? wait : shortage(board, startedFrom);
    }

    private PostingWait shortage(Board board, Long startedFrom) {
        var form = new ArticleForm();
        form.startFrom(startedFrom);
        return SignedInMember.id().flatMap(id -> points.shortage(board, id, form)).orElse(null);
    }

    private PostingWait limit(BoardPermissions permissions) {
        return SignedInMember.id().flatMap(id -> limits.waiting(PostingKind.ARTICLE, id, permissions.manage())).orElse(null);
    }

    /**
     * Refuses to open the form of a new post or an answer while the member may not send it: 429 for a limit, 403 when they
     * cannot pay for it.
     *
     * @param startedFrom the post put up again, {@code null} for a new one
     */
    public void requirePostOpen(Board board, BoardPermissions permissions, Long startedFrom) {
        refuse(limit(permissions), HttpStatus.TOO_MANY_REQUESTS);
        refuse(shortage(board, startedFrom), HttpStatus.FORBIDDEN);
    }

    private static void refuse(PostingWait wait, HttpStatus status) {
        if (wait != null) {
            throw new BusinessException(status, wait.message());
        }
    }
}
