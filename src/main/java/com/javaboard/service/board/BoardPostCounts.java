package com.javaboard.service.board;

import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * The number of posts in a board's plain list (no search, every member's posts, notices left out), kept in memory
 * for {@code javaboard.board.count-cache} (1 minute) and forgotten when a post of the board is written, deleted,
 * moved or made a notice. Counting a board of 100,000 posts on every list page took 85% of the database's time in
 * the load test. A change made outside those steps (e.g. directly in the database) shows within the minute.
 */
@Component
public class BoardPostCounts {

    private static final int MAX_BOARDS = 10_000;

    private final RecentCache<Long, Long> counts;

    public BoardPostCounts(@Value("${javaboard.board.count-cache:1m}") Duration ttl) {
        this.counts = new RecentCache<>(MAX_BOARDS, ttl);
    }

    /** The board's count, from memory or {@code count} (then kept). */
    public long of(Long boardId, LongSupplier count) {
        var kept = counts.get(boardId);
        if (kept.isPresent()) {
            return kept.get();
        }
        long counted = count.getAsLong();
        counts.put(boardId, counted);
        return counted;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleSaved(ArticleSavedEvent event) {
        // An edit may make the post a notice, which leaves the count.
        forget(event.board().getId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleDeleting(ArticleDeletingEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleCopied(ArticleCopiedEvent event) {
        forget(event.target().getId());
        forget(event.sourceBoardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleFlagsChanged(ArticleFlagsChangedEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBoardDeleting(BoardDeletingEvent event) {
        forget(event.boardId());
    }

    /** Counts the board again on its next list. */
    public void forget(Long boardId) {
        if (boardId != null) {
            counts.removeIf(boardId::equals);
        }
    }
}
