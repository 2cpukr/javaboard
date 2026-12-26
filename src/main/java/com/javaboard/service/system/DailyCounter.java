package com.javaboard.service.system;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.common.Sha256;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

/**
 * Daily counts of something shown on the site (banners, popups) kept in memory ({@link PendingCounts}) and written to its
 * statistics table every {@code flushSeconds} and when the server stops, so a busy page costs no database write. Each item
 * has {@code kinds} counts a day (e.g. impressions and clicks), numbered from 0. Counts not yet written are lost if the
 * server dies; a failed write keeps them for the next batch. An owner may have a whole batch written {@link Together}
 * (one transaction for every item instead of one each): a failure then undoes and keeps the whole batch. {@link #countOnce}
 * counts a visitor once a day per item and kind (remembered by this server as a 64-bit hash until the day ends, at most
 * {@value #MAX_REMEMBERED}, some 60 MB; past that every one counts). Days
 * are dates of the storage time zone. An item is known by its id {@code I} (its text tells items apart). The owner bean calls {@link #tick()} every second and {@link #flush()} on stop.
 */
public class DailyCounter<I extends Comparable<? super I>> {

    public static final int MAX_REMEMBERED = 1_000_000;
    private static final Logger log = LoggerFactory.getLogger(DailyCounter.class);

    /** Writes one item's counts of a day; false when the item no longer exists (the counts are dropped). */
    @FunctionalInterface
    public interface Writer<I> {
        boolean add(I id, LocalDate day, long[] counts);
    }

    /** Runs the writes of one batch as one piece of work (e.g. in one transaction); throws when it was undone. */
    @FunctionalInterface
    public interface Together {
        void run(Runnable writes);
    }

    private record Key<I>(I id, LocalDate day) {
    }

    /** The visitors counted on a day; the next day starts a new one. */
    private record Counted(LocalDate day, ConcurrentHashMap<Long, Boolean> visitors) {
        private Counted(LocalDate day) {
            this(day, new ConcurrentHashMap<>());
        }
    }

    private final String name;
    private final int kinds;
    private final Writer<I> writer;
    private final StorageTimeZone storageTimeZone;
    private final IntSupplier flushSeconds;
    private final boolean scheduled;
    /** {@code null}: each item is written on its own. */
    private final Together together;
    private final PendingCounts<Key<I>, long[]> pending;
    private volatile Counted counted = new Counted(null);
    private final QueueActivity activity = new QueueActivity();

    public DailyCounter(String name, int kinds, Writer<I> writer, StorageTimeZone storageTimeZone, IntSupplier flushSeconds,
                        boolean scheduled) {
        this(name, kinds, writer, storageTimeZone, flushSeconds, scheduled, null);
    }

    /** @param together what runs a batch's writes as one piece of work; a failure of it keeps the whole batch */
    public DailyCounter(String name, int kinds, Writer<I> writer, StorageTimeZone storageTimeZone, IntSupplier flushSeconds,
                        boolean scheduled, Together together) {
        this.together = together;
        this.name = name;
        this.kinds = kinds;
        this.writer = writer;
        this.storageTimeZone = storageTimeZone;
        this.flushSeconds = flushSeconds;
        this.scheduled = scheduled;
        this.pending = new PendingCounts<>(name + " counts", together == null ? 1 : Integer.MAX_VALUE,
                PendingCounts.AfterFailure.STOP, DailyCounter::sum, activity, this::write);
    }

    /** Counts unless {@code visitor} was already counted for this item and kind today; true when counted. */
    public boolean countOnce(I id, int kind, String visitor) {
        var day = today();
        var today = counted(day).visitors();
        if (today.mappingCount() < MAX_REMEMBERED
                && today.putIfAbsent(Sha256.first64(id + "|" + kind + "|" + visitor), true) != null) {
            return false;
        }
        add(new Key<>(id, day), kind);
        return true;
    }

    /** The item's count of {@code kind} kept in memory, not written yet. */
    public long pending(I id, int kind) {
        long total = 0;
        for (var entry : pending.waiting().entrySet()) {
            if (entry.getKey().id().equals(id)) {
                total += entry.getValue()[kind];
            }
        }
        return total;
    }

    /** Writes the counts once the interval has passed (the owner calls it every second). */
    public void tick() {
        if (scheduled) {
            pending.flushEvery(flushSeconds.getAsInt());
        }
    }

    /** Writes every count kept so far. */
    public void flush() {
        pending.flush();
    }

    /** One item's counts, or with {@link Together} everyone's as one piece of work. */
    private long write(Map<Key<I>, long[]> batch) {
        // In the order of the items, so two servers writing the same rows never wait on each other in a circle.
        var keys = batch.keySet().stream().sorted(Comparator.comparing((Key<I> key) -> key.id()).thenComparing(Key::day)).toList();
        var gone = new ArrayList<I>();
        Runnable writes = () -> {
            gone.clear();
            for (var key : keys) {
                if (!writer.add(key.id(), key.day(), batch.get(key))) {
                    gone.add(key.id());
                }
            }
        };
        if (together == null) {
            writes.run();
        } else {
            together.run(writes);
        }
        if (!gone.isEmpty()) {
            activity.dropped(gone.size());
            log.debug("Dropped the counts of deleted {} {}", name, gone);
        }
        return keys.size() - gone.size();
    }

    /** The counts kept and what the writes did, for the system status screen (one row per item and day). */
    public QueueStatus status(String label) {
        return activity.status(label, pending.size());
    }

    private Counted counted(LocalDate day) {
        var now = counted;
        if (day.equals(now.day())) {
            return now;
        }
        synchronized (this) {
            if (!day.equals(counted.day())) {
                counted = new Counted(day);
            }
            return counted;
        }
    }

    private void add(Key<I> key, int kind) {
        var one = new long[kinds];
        one[kind] = 1;
        pending.add(key, one);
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
