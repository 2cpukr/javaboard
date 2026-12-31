package com.javaboard.service.board;

import com.javaboard.service.common.RecentCache;
import com.javaboard.service.common.SharedReads;
import com.javaboard.service.traffic.BusyTimes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * The pages of 최근 게시글 ({@link RecentPosts}) as members see them, kept as long as a visitor's page (a site setting,
 * 5 s; {@link BusyTimes#memberCopyAge}): members who may list the same boards see the same posts, and PostgreSQL plans
 * their query over every board's partition anew each time (100 boards: 28 of the page's 51 ms). A post written, changed
 * or deleted on this server is seen at once, since every change starts new pages; comment counts and views may be
 * those seconds late. Kept per list of boards and those
 * of them narrowed to "일반판매", never shown to who may list others; nothing of the viewer is kept.
 */
@Component
class RecentPages {

    private static final int MAX_ENTRIES = 300;

    /** @param change how many changes there were when the page was asked for: a page read before one is not found after it */
    private record Key(long change, List<Long> boards, Set<Long> narrowed, int page) {
    }

    private final BusyTimes times;
    private final boolean on;
    private final AtomicLong changes = new AtomicLong();
    private final RecentCache<Key, Object> pages = new RecentCache<>(MAX_ENTRIES, RecentCache.FOREVER);
    private final SharedReads<Key> reads = new SharedReads<>(VisitorCache.WAIT);

    /** @param on off together with {@link VisitorCache}, for tests that change posts behind the events */
    RecentPages(BusyTimes times, @Value("${javaboard.board.visitor-cache:true}") boolean on) {
        this.times = times;
        this.on = on;
    }

    /** The kept page of the posts of these boards, or {@code load}'s (then kept). */
    @SuppressWarnings("unchecked")
    <T> T get(List<Long> boards, Set<Long> narrowed, int page, Supplier<T> load) {
        if (!on || times.memberCopyAge().isZero()) {
            return load.get();
        }
        var key = new Key(changes.get(), boards, narrowed, page);
        return reads.get(key, () -> pages.get(key).map(kept -> (T) kept), () -> {
            var read = load.get();
            pages.put(key, read, times.memberCopyAge());
            return read;
        });
    }

    @TransactionalEventListener(classes = {ArticleSavedEvent.class, ArticleDeletingEvent.class, ArticleCopiedEvent.class,
            ArticleFlagsChangedEvent.class, BoardUpdatedEvent.class, BoardDeletingEvent.class},
            phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChange() {
        changes.incrementAndGet();
    }
}
