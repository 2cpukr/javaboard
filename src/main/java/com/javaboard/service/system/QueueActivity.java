package com.javaboard.service.system;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * What a {@link MemoryQueue} did since the server started: items written and dropped, the last good write and the
 * last failure. Thread-safe; kept in memory only.
 */
public final class QueueActivity {

    private static final int MAX_ERROR = 300;

    private final AtomicLong written = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private volatile Instant lastWrite;
    private volatile Instant lastFailure;
    private volatile String lastError;

    /** A write that went through, of {@code items} items (0 when there was nothing to write). */
    public void wrote(long items) {
        written.addAndGet(items);
        lastWrite = Instant.now();
    }

    /** Items given up. */
    public void dropped(long items) {
        dropped.addAndGet(items);
    }

    /** A write that failed (its items are kept for the next time). */
    public void failed(Exception error) {
        lastFailure = Instant.now();
        var text = error.toString();
        lastError = text.length() > MAX_ERROR ? text.substring(0, MAX_ERROR) + "…" : text;
    }

    public QueueStatus status(String label, long pending) {
        return new QueueStatus(label, pending, written.get(), dropped.get(), lastWrite, lastFailure, lastError);
    }
}
