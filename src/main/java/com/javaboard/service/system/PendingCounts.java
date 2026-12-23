package com.javaboard.service.system;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BinaryOperator;

/**
 * Numbers added up in memory by key and written to their table now and then, so that counting costs no database write.
 * {@link #flush} takes what was counted so far and hands it to the {@link Writer} in batches; a batch whose write fails
 * is added back and written the next time. Counts not yet written are lost if the server dies. The owner bean calls
 * {@link #flush} on its schedule and when the server stops. {@link DailyCounter} is this for items counted by the day.
 *
 * @param <K> what is counted (a record)
 * @param <V> its numbers, never changed in place
 */
public final class PendingCounts<K, V> {

    private static final Logger log = LoggerFactory.getLogger(PendingCounts.class);

    /** Writes one batch, all of it or (throwing) nothing, and returns how many it wrote for the system status screen. */
    @FunctionalInterface
    public interface Writer<K, V> {
        long write(Map<K, V> batch);
    }

    /** What a failed batch means for the batches after it. */
    public enum AfterFailure {
        /** They wait too: the database is most likely away, and each would wait for it. */
        STOP,
        /** They are written: the failure is most likely about a row of that batch. */
        GO_ON
    }

    private final String name;
    private final int batchSize;
    private final AfterFailure afterFailure;
    private final BinaryOperator<V> plus;
    private final QueueActivity activity;
    private final Writer<K, V> writer;
    private final ConcurrentHashMap<K, V> pending = new ConcurrentHashMap<>();
    private volatile Instant lastFlush = Instant.now();

    /**
     * @param name      what is counted, for the server's log
     * @param batchSize the most keys in one batch; {@link Integer#MAX_VALUE}: everything in one
     * @param plus      adds the later numbers (second) to the earlier ones (first)
     * @param activity  the owner's, told of every write and failure (the writer itself tells of what it drops)
     */
    public PendingCounts(String name, int batchSize, AfterFailure afterFailure, BinaryOperator<V> plus,
                         QueueActivity activity, Writer<K, V> writer) {
        this.name = name;
        this.batchSize = Math.max(1, batchSize);
        this.afterFailure = afterFailure;
        this.plus = plus;
        this.activity = activity;
        this.writer = writer;
    }

    public void add(K key, V numbers) {
        pending.merge(key, numbers, plus);
    }

    /** Whether {@code key} may be added without keeping more than {@code max} keys. */
    public boolean hasRoom(K key, int max) {
        return pending.size() < max || pending.containsKey(key);
    }

    /** What is counted and not written yet. */
    public Map<K, V> waiting() {
        return Collections.unmodifiableMap(pending);
    }

    public int size() {
        return pending.size();
    }

    /** {@link #flush} once {@code seconds} have passed since the last one, for an owner that asks every second. */
    public void flushEvery(int seconds) {
        if (Duration.between(lastFlush, Instant.now()).toSeconds() >= seconds) {
            flush();
        }
    }

    /** Writes what was counted so far. */
    public synchronized void flush() {
        lastFlush = Instant.now();
        var keys = List.copyOf(pending.keySet());
        if (keys.isEmpty()) {
            activity.wrote(0);
        }
        for (int from = 0; from < keys.size(); ) {
            int to = (int) Math.min(keys.size(), (long) from + batchSize);
            if (!write(keys.subList(from, to)) && afterFailure == AfterFailure.STOP) {
                return;
            }
            from = to;
        }
    }

    private boolean write(List<K> keys) {
        var batch = new HashMap<K, V>();
        keys.forEach(key -> batch.put(key, pending.remove(key)));
        try {
            activity.wrote(writer.write(Collections.unmodifiableMap(batch)));
            return true;
        } catch (RuntimeException e) {
            batch.forEach((key, numbers) -> pending.merge(key, numbers, (later, earlier) -> plus.apply(earlier, later)));
            activity.failed(e);
            log.warn("Could not write {} {}, kept for the next time: {}", batch.size(), name, e.toString());
            return false;
        }
    }
}
