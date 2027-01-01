package com.javaboard.service.common;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A small in-memory map of the most recently used entries (at most {@code maxSize}; the least recently used goes
 * first), each kept up to {@code ttl}. Thread-safe. For values worth reusing for a short time on this server only.
 */
public final class RecentCache<K, V> {

    /** A time to live for entries that only the size limit removes. */
    public static final Duration FOREVER = Duration.ofDays(36_500);

    private record Entry<V>(V value, Instant until) {
    }

    private final Duration ttl;
    private final Map<K, Entry<V>> entries;

    public RecentCache(int maxSize, Duration ttl) {
        this.ttl = ttl;
        this.entries = new LinkedHashMap<>(Math.min(maxSize, 1024), 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, Entry<V>> eldest) {
                return size() > maxSize;
            }
        };
    }

    /** The live value kept for {@code key}; empty when there is none or it is older than the time to live. */
    public synchronized Optional<V> get(K key) {
        var entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (!entry.until().isAfter(Instant.now())) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    /** Keeps {@code value} for {@code key} (nothing when the time to live is zero). */
    public synchronized void put(K key, V value) {
        put(key, value, ttl);
    }

    /** Keeps {@code value} for {@code key} for {@code timeToLive} instead of the cache's (nothing when zero). */
    public synchronized void put(K key, V value, Duration timeToLive) {
        if (timeToLive.isPositive()) {
            entries.put(key, new Entry<>(value, Instant.now().plus(timeToLive)));
        }
    }

    /** Drops the entries whose key matches. */
    public synchronized void removeIf(Predicate<K> key) {
        entries.keySet().removeIf(key);
    }
}
