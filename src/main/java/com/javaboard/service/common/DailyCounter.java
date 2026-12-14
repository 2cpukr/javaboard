package com.javaboard.service.common;

import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

/**
 * Daily counts of something shown on the site (banners, popups) kept in memory and written to its statistics table in
 * batches, every {@code flushSeconds} and when the server stops, so a busy page costs no database write. Each item
 * has {@code kinds} counts a day (e.g. impressions and clicks), numbered from 0. Counts not yet written are lost if the
 * server dies; a failed write keeps them for the next batch. {@link #countOnce} counts a visitor (IP) once a day per
 * item and kind (remembered by this server, at most {@value #MAX_REMEMBERED} a day; past that every one counts). Days
 * are dates of the storage time zone. The owner bean calls {@link #tick()} every second and {@link #flush()} on stop.
 */
public class DailyCounter {

    public static final int MAX_REMEMBERED = 200_000;
    private static final Logger log = LoggerFactory.getLogger(DailyCounter.class);

    /** Writes one item's counts of a day; false when the item no longer exists (the counts are dropped). */
    @FunctionalInterface
    public interface Writer {
        boolean add(Long id, LocalDate day, long[] counts);
    }

    private record Key(Long id, LocalDate day) {
    }

    private final String name;
    private final int kinds;
    private final Writer writer;
    private final StorageTimeZone storageTimeZone;
    private final IntSupplier flushSeconds;
    private final boolean scheduled;
    private final ConcurrentHashMap<Key, long[]> pending = new ConcurrentHashMap<>();
    private final Set<String> countedToday = ConcurrentHashMap.newKeySet();
    private volatile LocalDate countedDay;
    private volatile Instant lastFlush = Instant.now();
    private final QueueActivity activity = new QueueActivity();

    public DailyCounter(String name, int kinds, Writer writer, StorageTimeZone storageTimeZone, IntSupplier flushSeconds,
                        boolean scheduled) {
        this.name = name;
        this.kinds = kinds;
        this.writer = writer;
        this.storageTimeZone = storageTimeZone;
        this.flushSeconds = flushSeconds;
        this.scheduled = scheduled;
    }

    /** Adds one to the item's count of {@code kind} today. */
    public void count(Long id, int kind) {
        add(new Key(id, today()), kind);
    }

    /** Counts unless {@code visitor} was already counted for this item and kind today; true when counted. */
    public boolean countOnce(Long id, int kind, String visitor) {
        var day = today();
        if (!day.equals(countedDay)) {
            countedDay = day;
            countedToday.clear();
        }
        if (countedToday.size() < MAX_REMEMBERED && !countedToday.add(id + "|" + kind + "|" + visitor)) {
            return false;
        }
        add(new Key(id, day), kind);
        return true;
    }

    /** The item's count of {@code kind} kept in memory, not written yet. */
    public long pending(Long id, int kind) {
        long total = 0;
        for (var entry : pending.entrySet()) {
            if (entry.getKey().id().equals(id)) {
                total += entry.getValue()[kind];
            }
        }
        return total;
    }

    /** Writes the counts once the interval has passed (the owner calls it every second). */
    public void tick() {
        if (scheduled && Duration.between(lastFlush, Instant.now()).toSeconds() >= flushSeconds.getAsInt()) {
            flush();
        }
    }

    /** Writes every count kept so far. */
    public synchronized void flush() {
        lastFlush = Instant.now();
        long written = 0;
        for (var key : pending.keySet()) {
            var counts = pending.remove(key);
            if (counts == null) {
                continue;
            }
            try {
                if (writer.add(key.id(), key.day(), counts)) {
                    written++;
                } else {
                    activity.dropped(1);
                    log.debug("Dropped the counts of deleted {} {}", name, key.id());
                }
            } catch (RuntimeException exception) {
                pending.merge(key, counts, DailyCounter::sum);
                activity.wrote(written);
                activity.failed(exception);
                log.warn("Could not write {} statistics, kept for the next batch: {}", name, exception.toString());
                return;
            }
        }
        activity.wrote(written);
    }

    /** The counts kept and what the writes did, for the system status screen (one row per item and day). */
    public QueueStatus status(String label) {
        return activity.status(label, pending.size());
    }

    private void add(Key key, int kind) {
        var one = new long[kinds];
        one[kind] = 1;
        pending.merge(key, one, DailyCounter::sum);
    }

    private static long[] sum(long[] a, long[] b) {
        var total = a.clone();
        for (int i = 0; i < total.length; i++) {
            total[i] += b[i];
        }
        return total;
    }

    private LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }
}
