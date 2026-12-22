package com.javaboard.service.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * One value every request asks for (a site setting, the block rules), kept in memory and read again at most every
 * {@code ttl}. A database that stops answering must not hold each request here: when the read fails the last value
 * stays and is asked for again only {@link #RETRY} later, and while one request reads the others use the last value.
 * Before the first read, and after {@link #clear()}, there is no last value: each request reads, and a failure is thrown;
 * so is the one failure of a read inside a transaction.
 */
public final class KeptValue<T> {

    private static final Logger log = LoggerFactory.getLogger(KeptValue.class);
    static final Duration RETRY = Duration.ofSeconds(10);

    private record Kept<T>(T value, Instant until) {
    }

    private final Duration ttl;
    private final AtomicBoolean reading = new AtomicBoolean();
    private volatile Kept<T> kept;

    /** A zero {@code ttl} keeps nothing: every call reads. */
    public KeptValue(Duration ttl) {
        this.ttl = ttl;
    }

    public T get(Instant now, Supplier<T> read) {
        var last = kept;
        if (last == null) {
            return keep(read.get(), now);
        }
        if (now.isBefore(last.until()) || !reading.compareAndSet(false, true)) {
            return last.value();
        }
        try {
            return keep(read.get(), now);
        } catch (RuntimeException e) {
            log.warn("A kept value was not read again, the last one stays: {}", e.toString());
            kept = new Kept<>(last.value(), now.plus(RETRY));
            // The failed read has already spoiled a transaction around it: its error, not a later one at the commit.
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                throw e;
            }
            return last.value();
        } finally {
            reading.set(false);
        }
    }

    private T keep(T value, Instant now) {
        if (!ttl.isZero()) {
            kept = new Kept<>(value, now.plus(ttl));
        }
        return value;
    }

    /** Forgets the value, so the next call reads. */
    public void clear() {
        kept = null;
    }
}
