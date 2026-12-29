package com.javaboard.service.board;

import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.system.DailyCounter;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A post's view count, web and app: each reader counts once a day per post (a member by account, a visitor by address
 * and browser, the app by its sign-in or address), remembered in memory, and the counts are written in one batch every
 * {@code javaboard.board.view-flush-seconds} (10) and when the server stops, so reading a post needs no session and no
 * database write. Search robots and the post's own author are not counted. Counts not yet written are lost if the server dies; {@code 0} writes
 * each view at once (tests).
 */
@Component
public class ArticleViews implements MemoryQueue {

    private static final int VIEWS = 0;

    private final ArticleRepository articles;
    private final NewTransaction transaction;
    private final ApplicationEventPublisher events;
    private final DailyCounter<Long> counts;
    private final boolean immediate;
    private final SiteRestrictions restrictions;
    /** The board of each post whose views wait to be written (the posts table is partitioned by board). */
    private final Map<Long, Long> boards = new ConcurrentHashMap<>();
    /** The posts written by the batch under way ({@link DailyCounter#flush} runs one batch at a time). */
    private List<Long> written;

    public ArticleViews(ArticleRepository articles, NewTransaction transaction, ApplicationEventPublisher events,
                        StorageTimeZone storageTimeZone, SiteRestrictions restrictions,
                        @Value("${javaboard.board.view-flush-seconds:10}") int flushSeconds) {
        this.articles = articles;
        this.restrictions = restrictions;
        this.transaction = transaction;
        this.events = events;
        this.immediate = flushSeconds <= 0;
        this.counts = new DailyCounter<>("view", 1, (id, day, counted) -> write(id, counted[VIEWS]), storageTimeZone,
                () -> flushSeconds, !immediate, this::writeTogether);
    }

    /**
     * Counts {@code reader}'s view of the post unless they already read it today or wrote it ({@code viewerId}, the
     * signed-in account or {@code null}; the post is already read for the page, so this needs no query). Nothing is counted while the site is read-only.
     */
    public void count(String reader, ArticleHead article, Long viewerId) {
        if (article.isWrittenBy(viewerId) || restrictions.readOnly()) {
            return;
        }
        if (counts.countOnce(article.getId(), VIEWS, reader)) {
            var board = article.getBoard();
            if (board != null) {
                boards.put(article.getId(), board.getId());
            }
            if (immediate) {
                counts.flush();
            }
        }
    }

    /** Views of the post counted but not written yet (added to what the post page shows). */
    public long pending(Long articleId) {
        return counts.pending(articleId, VIEWS);
    }

    /**
     * The views the post page shows for a post read before its view was counted: its count as read plus those not
     * written yet. Written at once ({@code view-flush-seconds} 0, tests), the count is read again instead.
     */
    public long shown(ArticleHead article) {
        if (immediate) {
            return articles.findViewCount(article.getId()).orElse(article.getViewCount());
        }
        return article.getViewCount() + pending(article.getId());
    }

    @JobLabel("글 조회수 쓰기")
    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void tick() {
        counts.tick();
    }

    @PreDestroy
    public void flush() {
        counts.flush();
    }

    /**
     * One batch: the views of every post read since the last one in one transaction (one commit instead of one per
     * post), then one event for them all once it committed (the popular-post check reads the new counts).
     */
    private void writeTogether(Runnable writes) {
        var counted = new ArrayList<Long>();
        written = counted;
        try {
            transaction.run(writes);
        } finally {
            written = null;
        }
        if (!counted.isEmpty()) {
            events.publishEvent(new ArticleCountedEvent(counted));
        }
    }

    private boolean write(Long articleId, long views) {
        int count = (int) Math.min(views, Integer.MAX_VALUE);
        // With its board the update looks in one partition; a post moved to another board since is found by its id.
        var boardId = boards.remove(articleId);
        int updated = boardId == null ? 0 : articles.addViewsOnBoard(boardId, articleId, count);
        if (updated == 0) {
            updated = articles.addViews(articleId, count);
        }
        if (updated == 0) {
            return false;
        }
        var counted = written;
        if (counted != null) {
            counted.add(articleId);
        }
        return true;
    }

    @Override
    public QueueStatus queueStatus() {
        return counts.status("글 조회수");
    }
}
