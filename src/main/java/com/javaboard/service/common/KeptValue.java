package com.javaboard.service.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * One value many requests ask for (a site setting, the block rules, the live banners), kept in memory and read again at most every
 * {@code ttl}. A database that stops answering must not hold each request here: when the read fails the last value
 * stays and is asked for again only {@link #RETRY} later, and while one request reads the others use the last value.
 * Before the first read, and after {@link #clear()}, there is no last value: each request reads, and a failure is thrown;
 * so is the one failure of a read inside a transaction. A value read while {@link #clear()} was called may be from
 * before the change, so it is given to its caller but not kept.
 */
public final class KeptValue<T> {

    private static final Logger log = LoggerFactory.getLogger(KeptValue.class);
    static final Duration RETRY = Duration.ofSeconds(10);

    private record Kept<T>(T value, Instant until) {
    }

    private final Duration ttl;
    private final AtomicBoolean reading = new AtomicBoolean();
    /** Counts the clears, so what was read before one is not kept after it. */
    private final AtomicLong clears = new AtomicLong();
    private volatile Kept<T> kept;

    /** A zero {@code ttl} keeps nothing: every call reads. */
    public KeptValue(Duration ttl) {
        this.ttl = ttl;
    }

    /** {@link #get(Instant, Supplier)} as of now. */
    public T get(Supplier<T> read) {
        return get(Instant.now(), read);
    }

    public T get(Instant now, Supplier<T> read) {
        long before = clears.get();
        var last = kept;
        if (last == null) {
            return keep(before, read.get(), now.plus(ttl));
        }
        if (now.isBefore(last.until()) || !reading.compareAndSet(false, true)) {
            return last.value();
        }
        try {
            return keep(before, read.get(), now.plus(ttl));
        } catch (RuntimeException e) {
            log.warn("A kept value was not read again, the last one stays: {}", e.toString());
            keep(before, last.value(), now.plus(RETRY));
            // The failed read has already spoiled a transaction around it: its error, not a later one at the commit.
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                throw e;
            }
            return last.value();
        } finally {
            reading.set(false);
        }
    }

    /** Keeps what was read when {@link #clears} stood at {@code before}, unless it was cleared since. */
    private synchronized T keep(long before, T value, Instant until) {
        if (!ttl.isZero() && clears.get() == before) {
            kept = new Kept<>(value, until);
        }
        return value;
    }

    /** Forgets the value, so the next call reads. */
    public synchronized void clear() {
        clears.incrementAndGet();
        kept = null;
    }

    /** {@link #clear()} when the kept value matches, or when none is known yet because it is being read. */
    public void clearIf(Predicate<T> changed) {
        var last = kept;
        if (last == null || reading.get() || changed.test(last.value())) {
            clear();
        }
    }
}
