package com.javaboard.service.board;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.common.SharedReads;
import com.javaboard.service.traffic.BusyTimes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * What visitors (not signed in) see of the boards, kept for a few seconds (a site setting, 5 s; {@link BusyTimes}): a
 * board's list page, a post and a page of its comments are the same for every visitor, so within those seconds the
 * database answers once however many visitors or robots open the page. Requests that arrive together while nothing is
 * kept wait for the one that reads (only for the same page, at most {@link #WAIT}); when that read fails or takes longer,
 * each reads for itself (design review 03, R03). Signed-in members, searches and moderators always read afresh; a change
 * shows to visitors within those seconds. Nothing of a person is kept.
 * <p>
 * While the site is busy the copies are shown for longer (a site setting, 60 s), and nobody waits for a page that has
 * one: in the last quarter of its time one request reads it again while the others go on with the copy, and when that
 * read finds no connection the copy stays until its time is over. What a page otherwise reads every time comes from here
 * too then ({@link #whenBusy}), so that a page with copies needs no database connection at all.
 */
@Component
public class VisitorCache {

    private static final int MAX_ENTRIES = 2_000;
    /** How long a request waits for another's read of the same page before reading for itself. */
    static final Duration WAIT = Duration.ofSeconds(5);

    private record Copy(Object value, Instant readAt) {

        private boolean youngerThan(Duration age) {
            return Instant.now().isBefore(readAt.plus(age));
        }
    }

    private final BusyTimes times;
    private final NewTransaction transaction;
    private final boolean on;
    private final RecentCache<Key, Copy> copies = new RecentCache<>(MAX_ENTRIES, RecentCache.FOREVER);
    private final SharedReads<Key> reads = new SharedReads<>(WAIT);
    /** The copies being read again before their time is over. */
    private final Set<Key> renewing = ConcurrentHashMap.newKeySet();

    /** @param on {@code javaboard.board.visitor-cache}: tests that read as visitors what they just wrote turn it off */
    public VisitorCache(BusyTimes times, NewTransaction transaction,
                        @Value("${javaboard.board.visitor-cache:true}") boolean on) {
        this.times = times;
        this.transaction = transaction;
        this.on = on;
    }

    /** The kept value of this kind for these parts, or {@code load}'s (then kept). */
    public <T> T get(String kind, Supplier<T> load, Object... parts) {
        if (!on) {
            return load.get();
        }
        return copy(new Key(kind, List.of(parts)), load, times.busy());
    }

    /**
     * {@link #get} while the site is busy, {@code load}'s value otherwise: for what a visitor's page reads afresh as long
     * as the database keeps up. {@code load} refuses by throwing, and what it lets through is let through for every visitor.
     */
    public <T> T whenBusy(String kind, Supplier<T> load, Object... parts) {
        return on && times.busy() ? copy(new Key(kind, List.of(parts)), load, true) : load.get();
    }

    @SuppressWarnings("unchecked")
    private <T> T copy(Key key, Supplier<T> load, boolean busy) {
        var age = times.visitorCopyAge();
        if (age.isZero()) {
            return load.get();
        }
        if (busy) {
            var kept = copies.get(key).filter(copy -> copy.youngerThan(age));
            if (kept.isPresent()) {
                return kept.get().youngerThan(age.multipliedBy(3).dividedBy(4)) ? (T) kept.get().value()
                        : renewed(key, load, (T) kept.get().value());
            }
        }
        return reads.get(key, () -> copies.get(key).filter(copy -> copy.youngerThan(age)).map(copy -> (T) copy.value()),
                () -> keep(key, load.get()));
    }

    /** {@code kept}, unless this is the request that reads it again and the database answers. */
    private <T> T renewed(Key key, Supplier<T> load, T kept) {
        if (!renewing.add(key)) {
            return kept;
        }
        try {
            // Apart from the caller's transaction, which a failed read would spoil.
            return keep(key, transaction.get(load));
        } catch (DataAccessException | TransactionException noAnswer) {
            return kept;
        } finally {
            renewing.remove(key);
        }
    }

    private <T> T keep(Key key, T value) {
        copies.put(key, new Copy(value, Instant.now()), times.longestCopyAge());
        return value;
    }

    private record Key(String kind, List<Object> parts) {
    }
}
