package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * The number of posts in a board's plain list (no search, every member's posts, notices left out), kept in memory
 * and counted again every site setting {@value #KEY} minutes (60; 0: counted on every list). In between a new post adds one and
 * a deleted post takes one away, so a busy board is not counted on every post; a move, a copy or a notice change
 * counts the board again. The number need not be exact (it numbers the list and its pages): whatever drifts, such as
 * an edit that makes a post a notice or a change made directly in the database, is right again at the next count.
 * Counting a board of 100,000 posts on every list page took 85% of the database's time in the load test.
 */
@Component
public class BoardPostCounts implements SiteSettingDefinitions {

    public static final String KEY = "board.count_cache_minutes";
    static final int DEFAULT = 60;
    static final int MAX = 1440;
    private static final int MAX_BOARDS = 10_000;

    private final CachedSetting<Integer> minutes;
    private final RecentCache<Long, AtomicLong> counts = new RecentCache<>(MAX_BOARDS, RecentCache.FOREVER);

    public BoardPostCounts(SiteSettingRepository settings,
                           @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.minutes = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "게시판 목록의 전체 글 수를 몇 분마다 다시 셀지 (0이면 목록마다 셈, 0~1440; 그사이 새 글은 더하고 지운 글은 뺌)",
                "글 수 다시 세기 간격은 0~1440 사이의 정수(분)로 입력하세요."));
    }

    /** The board's count, from memory or {@code count} (then kept). */
    public long of(Long boardId, LongSupplier count) {
        var kept = counts.get(boardId);
        if (kept.isPresent()) {
            return Math.max(kept.get().get(), 0);
        }
        long counted = count.getAsLong();
        int keep = minutes.get();
        if (keep > 0) {
            counts.put(boardId, new AtomicLong(counted), Duration.ofMinutes(keep));
        }
        return counted;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleSaved(ArticleSavedEvent event) {
        if (!event.created()) {
            return;
        }
        if (event.form() != null && event.form().isNotice()) {
            forget(event.board().getId()); // a notice is not counted, if it really became one
        } else {
            add(event.board().getId(), 1);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleDeleting(ArticleDeletingEvent event) {
        add(event.boardId(), -1);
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

    @TransactionalEventListener(fallbackExecution = true)
    public void onSettingSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            minutes.evict();
            counts.removeIf(boardId -> true);
        }
    }

    private void add(Long boardId, int change) {
        if (boardId != null) {
            counts.get(boardId).ifPresent(count -> count.addAndGet(change));
        }
    }

    /** Counts the board again on its next list. */
    public void forget(Long boardId) {
        if (boardId != null) {
            counts.removeIf(boardId::equals);
        }
    }
}
