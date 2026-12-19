package com.javaboard.service.board;

import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * What visitors (not signed in) see of the boards, kept for a few seconds ({@code javaboard.board.visitor-cache},
 * 5 s; 0: off): a board's list page, a post and a page of its comments are the same for every visitor, so within
 * those seconds the database answers once however many visitors or robots open the page. Requests that arrive together
 * while nothing is kept each read for themselves (design review 03, R03: measured before adding a wait). Signed-in members, searches and
 * moderators always read afresh; a change shows to visitors within those seconds. Nothing of a person is kept.
 */
@Component
public class VisitorCache {

    private static final int MAX_ENTRIES = 2_000;

    private final RecentCache<Key, Object> entries;
    private final boolean on;

    public VisitorCache(@Value("${javaboard.board.visitor-cache:5s}") Duration timeToLive) {
        this.on = !timeToLive.isZero() && !timeToLive.isNegative();
        this.entries = new RecentCache<>(MAX_ENTRIES, on ? timeToLive : Duration.ofNanos(1));
    }

    /** The kept value of this kind for these parts, or {@code load}'s (then kept). */
    @SuppressWarnings("unchecked")
    public <T> T get(String kind, Supplier<T> load, Object... parts) {
        if (!on) {
            return load.get();
        }
        var key = new Key(kind, List.of(parts));
        var kept = entries.get(key);
        if (kept.isPresent()) {
            return (T) kept.get();
        }
        var value = load.get();
        entries.put(key, value);
        return value;
    }

    private record Key(String kind, List<Object> parts) {
    }
}
