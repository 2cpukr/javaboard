package com.javaboard.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Counts events per key within a fixed window that starts at the key's first event. Kept in memory, so each server
 * instance counts on its own and counts restart with the server. The number of keys is capped so that a flood of
 * distinct keys cannot exhaust memory: expired windows are dropped first (at most once a second), and when the map
 * is still full, new keys are not tracked while the keys already counted keep their counts.
 */
public final class WindowedCounter {

    private record Window(Instant start, int count) {
    }

    private final Supplier<Duration> window;
    private final int maxKeys;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    /** When the full map was last swept; sweeps happen at most once a second so a key flood costs little CPU. */
    private volatile Instant lastSweep = Instant.MIN;

    public WindowedCounter(Duration window, int maxKeys, Clock clock) {
        this(() -> window, maxKeys, clock);
    }

    /** A window read on every use, so a changed setting applies at once (to windows already started too). */
    WindowedCounter(Supplier<Duration> window, int maxKeys, Clock clock) {
        this.window = window;
        this.maxKeys = maxKeys;
        this.clock = clock;
    }

    /** Adds one event for the key and returns the count in its current window (0 when the key is not tracked). */
    public int increment(String key) {
        if (key == null) {
            return 0;
        }
        var now = clock.instant();
        if (!windows.containsKey(key) && windows.size() >= maxKeys) {
            if (now.isAfter(lastSweep.plusSeconds(1))) {
                lastSweep = now;
                windows.values().removeIf(existing -> isExpired(existing, now));
            }
            if (windows.size() >= maxKeys) {
                return 0;
            }
        }
        return windows.compute(key, (k, existing) -> existing == null || isExpired(existing, now)
                ? new Window(now, 1) : new Window(existing.start(), existing.count() + 1)).count();
    }

    /** The count in the key's current window. */
    public int count(String key) {
        if (key == null) {
            return 0;
        }
        var existing = windows.get(key);
        return existing == null || isExpired(existing, clock.instant()) ? 0 : existing.count();
    }

    /** How long until the key's current window ends (zero when it has none). */
    public Duration remaining(String key) {
        var existing = key == null ? null : windows.get(key);
        var now = clock.instant();
        return existing == null || isExpired(existing, now) ? Duration.ZERO
                : Duration.between(now, existing.start().plus(window.get()));
    }

    void reset(String key) {
        if (key != null) {
            windows.remove(key);
        }
    }

    /** Forgets the count of every key that {@code matches}. */
    void resetAll(Predicate<String> matches) {
        windows.keySet().removeIf(matches);
    }

    void clear() {
        windows.clear();
    }

    private boolean isExpired(Window existing, Instant now) {
        return !now.isBefore(existing.start().plus(window.get()));
    }
}
