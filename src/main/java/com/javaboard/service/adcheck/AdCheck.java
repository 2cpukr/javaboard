package com.javaboard.service.adcheck;

import com.javaboard.domain.board.Board;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.board.ArticleOpenedEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.comment.CommentTextChangedEvent;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Finding advertisements with an AI (docs/features/05-ad-check.md): a post or, with {@link AdCheckSettings#comments}, a comment
 * written, edited or opened by its author (no longer secret) on a board that asks for it ({@code Board.findsAds}) is
 * queued, and {@link AdChecker} looks at it after the commit, so posting never waits for it.
 */
@Component
class AdCheck {

    private final AiChat ai;
    private final AdCheckSettings settings;
    private final OutboxQueue queue;
    private final BoardDirectory boards;

    AdCheck(AiChat ai, AdCheckSettings settings, OutboxQueue queue, BoardDirectory boards) {
        this.boards = boards;
        this.ai = ai;
        this.settings = settings;
        this.queue = queue;
    }

    @EventListener
    @Order(ArticleSavedEvent.AFTER_TEXT)
    public void onSaved(ArticleSavedEvent event) {
        post(event.board(), event.articleId());
    }

    @EventListener
    public void onOpened(ArticleOpenedEvent event) {
        post(event.board(), event.articleId());
    }

    private void post(Board board, Long articleId) {
        if (board.findsAds() && ai.configured(settings.model())) {
            queue.add(AdChecker.KIND, LookedAt.article(articleId).payload());
        }
    }

    @EventListener
    public void onCommentWritten(CommentWrittenEvent event) {
        if (event.authorId() != null) {
            comment(event.boardId(), event.commentId(), event.content());
        }
    }

    /** Edited, or no longer secret. */
    @EventListener
    public void onCommentChanged(CommentTextChangedEvent event) {
        comment(event.boardId(), event.commentId(), event.content());
    }

    private void comment(Long boardId, Long commentId, String readable) {
        if (settings.comments() && !SecretAccess.HIDDEN.equals(readable)
                && boards.byId(boardId).filter(BoardEntry::findsAds).isPresent() && ai.configured(settings.model())) {
            queue.add(AdChecker.KIND, LookedAt.comment(commentId).payload());
        }
    }
}
