package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

/**
 * The site-wide notices (전체 공지) listed above a board's own notices, on every page while not searching, on boards
 * that show them ({@code boards.show_global_notices}, on by default). Only notices of boards whose list the viewer may
 * see, and not the board's own posts (listed there as usual). The notices are kept in this server's memory for
 * {@link #TTL} and forgotten as soon as one of them or its board changes, so a board list reads no more posts.
 */
@Component
public class GlobalNotices {

    static final Duration TTL = Duration.ofMinutes(10);

    private final ArticleQueryService query;
    private final BoardAccess access;
    /** The notices and until when they are kept; {@code null}: read them again. */
    private record Kept(List<RecentArticle> notices, Instant until) {
    }

    private volatile Kept kept;

    public GlobalNotices(ArticleQueryService query, BoardAccess access) {
        this.query = query;
        this.access = access;
    }

    /** The notices to list on the board for this viewer; none while searching or on a board that hides them. */
    public List<RecentArticle> on(Board board, Authentication viewer, boolean searching) {
        if (searching || !board.showsGlobalNotices()) {
            return List.of();
        }
        var all = all();
        if (all.isEmpty()) {
            return all;
        }
        var listed = new HashSet<Long>();
        access.menu(viewer).forEach(group -> group.boards().forEach(entry -> listed.add(entry.id())));
        return all.stream().filter(notice -> !notice.boardId().equals(board.getId()) && listed.contains(notice.boardId()))
                .toList();
    }

    private List<RecentArticle> all() {
        var now = Instant.now();
        var found = kept;
        if (found != null && found.until().isAfter(now)) {
            return found.notices();
        }
        var notices = query.globalNotices();
        kept = new Kept(notices, now.plus(TTL));
        return notices;
    }

    /** Forgets the notices when one of them may have changed (its board's posts or comments, or the board). */
    private void forget(Long boardId) {
        var found = kept;
        if (found != null && found.notices().stream().anyMatch(notice -> notice.boardId().equals(boardId))) {
            kept = null;
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleFlagsChanged(ArticleFlagsChangedEvent event) {
        kept = null;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleSaved(ArticleSavedEvent event) {
        forget(event.board().getId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleDeleting(ArticleDeletingEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCommentWritten(CommentWrittenEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCommentDeleting(CommentDeletingEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBoardUpdated(BoardUpdatedEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBoardDeleting(BoardDeletingEvent event) {
        forget(event.boardId());
    }
}
