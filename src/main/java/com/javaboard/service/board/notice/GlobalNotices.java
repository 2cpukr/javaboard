package com.javaboard.service.board.notice;

import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDeletingEvent;
import com.javaboard.service.board.BoardUpdatedEvent;
import com.javaboard.service.board.ManagedBoards;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import com.javaboard.service.common.KeptValue;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.NoticeScope;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.List;

/**
 * The group and site-wide notices (그룹·전체 공지) listed above a board's own notices, on the web on the first page of its
 * list and in the app's answer with every page, while not searching, on boards that show them
 * ({@code boards.show_global_notices}, on by default): the site-wide ones on every
 * board, the group ones on the other boards of their group, each between its start and its end. Only notices of
 * boards whose list the viewer may see, and not the board's own posts (listed there as usual). The notices are kept in
 * this server's memory for {@link #TTL} and forgotten as soon as one of them or its board changes, so a board list
 * reads no more posts.
 */
@Component
public class GlobalNotices {

    static final Duration TTL = Duration.ofMinutes(10);

    private final ArticleQueryService query;
    private final BoardAccess access;
    private final ManagedBoards reach;
    private final KeptValue<List<WideNotice>> kept = new KeptValue<>(TTL);

    public GlobalNotices(ArticleQueryService query, BoardAccess access, ManagedBoards reach) {
        this.query = query;
        this.access = access;
        this.reach = reach;
    }

    /** The notices to list on the board for this viewer now; none while searching or on a board that hides them. */
    public List<ArticleQueryService.RecentArticle> on(Board board, Authentication viewer, boolean searching) {
        if (searching || !board.showsGlobalNotices()) {
            return List.of();
        }
        var now = Instant.now();
        var reaching = all().stream().filter(notice -> notice.showsAt(now) && notice.reaches(board)).toList();
        if (reaching.isEmpty()) {
            return List.of();
        }
        var listed = new HashSet<Long>();
        access.menu(viewer).forEach(group -> group.boards().forEach(entry -> listed.add(entry.id())));
        return reaching.stream().map(WideNotice::article).filter(notice -> listed.contains(notice.boardId())).toList();
    }

    private List<WideNotice> all() {
        return kept.get(this::read);
    }

    private List<WideNotice> read() {
        var reaches = new HashMap<Long, Optional<Set<Long>>>();
        return query.wideNotices().stream().map(notice -> notice.scope() != NoticeScope.SITE ? notice
                : notice.limitedTo(reaches.computeIfAbsent(notice.byId(),
                        id -> Optional.ofNullable(reach.of(id))).orElse(null))).toList();
    }

    /** Forgets the notices when one of them may have changed (its board's posts or comments, or the board). */
    private void forget(Long boardId) {
        kept.clearIf(notices -> notices.stream().anyMatch(notice -> notice.article().boardId().equals(boardId)));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleFlagsChanged(ArticleFlagsChangedEvent event) {
        kept.clear();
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
