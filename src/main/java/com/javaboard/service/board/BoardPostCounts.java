package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * The number of posts in a board's plain list (no search, every member's posts, notices too), kept in memory
 * and counted again every site setting {@value #KEY} minutes (60; 0: counted on every list). In between a new post adds one and
 * a deleted post takes one away, so a busy board is not counted on every post; a move or a copy counts
 * the board again. The number need not be exact (it numbers the list and its pages): whatever drifts, such as
 * a change made directly in the database, is right again at the next count.
 * Counting a board of 100,000 posts on every list page took 85% of the database's time in the load test.
 */
@Component
public class BoardPostCounts implements SiteSettingDefinitions {

    public static final String KEY = "board.count_cache_minutes";
    private static final int MAX_BOARDS = 10_000;
    private static final NumberSetting SETTING = new NumberSetting(KEY, 60, 0, 1440);

    private final CachedSetting<Integer> minutes;
    private final RecentCache<Long, AtomicLong> counts = new RecentCache<>(MAX_BOARDS, RecentCache.FOREVER);

    public BoardPostCounts(SettingCache settings) {
        this.minutes = settings.number(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SERVER;
    }

    /** Not one of the database's limits: as open to other administrators as before it came to this group. */
    @Override
    public boolean superAdminOnly(String key) {
        return false;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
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

    /**
     * Whether the board has at most {@code most} posts: by the kept count, else by {@code upToOneMore}, which counts no
     * further than one past it. A count that ended before that is the whole one, which is then kept too.
     */
    public boolean atMost(Long boardId, int most, LongSupplier upToOneMore) {
        var kept = counts.get(boardId);
        if (kept.isPresent()) {
            return kept.get().get() <= most;
        }
        long counted = upToOneMore.getAsLong();
        return counted <= most && of(boardId, () -> counted) <= most;
    }

    /**
     * How many posts these boards have together, up to {@code most}: the kept counts first; only when they do not reach it,
     * {@code read} gives the board id of each post of the boards without one, as many as are still missing. Were there
     * fewer, they are those boards' whole counts, which are then kept too.
     */
    public int together(Collection<Long> boardIds, int most, BiFunction<List<Long>, Integer, List<Long>> read) {
        long total = 0;
        var unknown = new ArrayList<Long>();
        for (var id : boardIds) {
            var kept = counts.get(id);
            if (kept.isPresent()) {
                total += Math.max(kept.get().get(), 0);
            } else {
                unknown.add(id);
            }
        }
        if (total >= most || unknown.isEmpty()) {
            return (int) Math.min(total, most);
        }
        int missing = (int) (most - total);
        var found = read.apply(unknown, missing);
        if (found.size() < missing) {
            var perBoard = found.stream().collect(Collectors.groupingBy(id -> id, Collectors.counting()));
            unknown.forEach(id -> of(id, () -> perBoard.getOrDefault(id, 0L)));
        }
        return (int) total + found.size();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleSaved(ArticleSavedEvent event) {
        if (event.created()) {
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
