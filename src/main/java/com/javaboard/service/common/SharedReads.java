package com.javaboard.service.common;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Requests that ask for the same thing at the same moment read it once: the first reads, the others wait for its
 * answer. When that read fails or takes longer than {@code wait}, each reads for itself. Other keys never wait.
 */
public final class SharedReads<K> {

    private final Duration wait;
    /** The reads under way, one per key. */
    private final ConcurrentHashMap<K, CompletableFuture<Object>> reading = new ConcurrentHashMap<>();

    public SharedReads(Duration wait) {
        this.wait = wait;
    }

    /** The value {@code kept} has, or {@code load}'s (which keeps it, when it is to be kept). */
    @SuppressWarnings("unchecked")
    public <T> T get(K key, Supplier<Optional<T>> kept, Supplier<T> load) {
        var found = kept.get();
        if (found.isPresent()) {
            return found.get();
        }
        var mine = new CompletableFuture<Object>();
        var other = reading.putIfAbsent(key, mine);
        if (other != null) {
            return waitFor((CompletableFuture<T>) (CompletableFuture<?>) other, load);
        }
        try {
            // Another request may have kept it between the look above and taking the read.
            var value = kept.get().orElseGet(load);
            mine.complete(value);
            return value;
        } catch (RuntimeException | Error e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            reading.remove(key, mine);
        }
    }

    private <T> T waitFor(CompletableFuture<T> other, Supplier<T> load) {
        try {
            return other.get(wait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return load.get();
        } catch (ExecutionException | TimeoutException e) {
            return load.get();
        }
    }
}
