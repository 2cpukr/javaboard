package com.javaboard.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Locks a key (an address, or an address with a username) for a while once it fails too often within the failure
 * window, in memory per server. Each lock is remembered for {@link LoginLimits#STRIKE_MEMORY} so that the next one
 * lasts twice as long ({@link LoginLimits#lockFor}). All maps are capped like {@link WindowedCounter}.
 */
final class FailureLock {

    private final WindowedCounter failures;
    private final WindowedCounter strikes;
    private final ConcurrentHashMap<String, Instant> locks = new ConcurrentHashMap<>();
    private final int maxKeys;
    private final Clock clock;

    FailureLock(Supplier<Duration> window, int maxKeys, Clock clock) {
        this.failures = new WindowedCounter(window, maxKeys, clock);
        this.strikes = new WindowedCounter(LoginLimits.STRIKE_MEMORY, maxKeys, clock);
        this.maxKeys = maxKeys;
        this.clock = clock;
    }

    /** When the key's lock ends, while it is locked. */
    Optional<Instant> lockedUntil(String key) {
        if (key == null) {
            return Optional.empty();
        }
        var until = locks.get(key);
        if (until == null) {
            return Optional.empty();
        }
        if (!clock.instant().isBefore(until)) {
            locks.remove(key, until);
            return Optional.empty();
        }
        return Optional.of(until);
    }

    /** Shows {@code locked} every key locked now and when its lock ends. */
    void forEachLocked(BiConsumer<String, Instant> locked) {
        var now = clock.instant();
        locks.forEach((key, until) -> {
            if (now.isBefore(until)) {
                locked.accept(key, until);
            }
        });
    }

    /**
     * Counts a failure; the {@code max}-th within the window locks the key, and its count starts again. How long the lock
     * lasts when this failure started one.
     */
    Optional<Duration> recordFailure(String key, int max, LoginLimits limits) {
        if (key == null || failures.increment(key) < max) {
            return Optional.empty();
        }
        failures.reset(key);
        var now = clock.instant();
        var lock = limits.lockFor(Math.max(1, strikes.increment(key)));
        if (!locks.containsKey(key) && locks.size() >= maxKeys) {
            locks.values().removeIf(end -> !now.isBefore(end));
            if (locks.size() >= maxKeys) {
                return Optional.empty();
            }
        }
        var before = locks.put(key, now.plus(lock));
        return before == null || !now.isBefore(before) ? Optional.of(lock) : Optional.empty();
    }

    /** How many more failures lock the key when the {@code max}-th does (0 while it is locked). */
    int triesLeft(String key, int max) {
        return lockedUntil(key).isPresent() ? 0 : Math.max(1, max - failures.count(key));
    }

    /** How long the key's next lock lasts. */
    Duration nextLock(String key, LoginLimits limits) {
        return limits.lockFor(strikes.count(key) + 1);
    }

    /** Forgets the key's failures after a successful sign-in (a lock and its strikes stay). */
    void reset(String key) {
        failures.reset(key);
    }

    /** Forgets everything about every key that {@code matches}, locks included. */
    void resetAll(Predicate<String> matches) {
        failures.resetAll(matches);
        strikes.resetAll(matches);
        locks.keySet().removeIf(matches);
    }

    void clear() {
        failures.clear();
        strikes.clear();
        locks.clear();
    }
}
