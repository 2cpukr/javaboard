package com.javaboard.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Stops guessing a password that guards something other than an account (e.g. a visitor's 상담 문의, found by its
 * contact and password), or another secret (which usernames exist): {@code failures} wrong tries for one key within {@code window} ({@code lock} unless given) lock that key for {@code lock},
 * doubled for each further lock within a day ({@link LoginLimits#lockFor}). While locked even the right password is
 * refused. Counted per key, not per address, so guesses spread over many addresses are stopped too. Keys are kept only
 * as hashes (a key can be a phone number or an email), in memory per server. The owner reads the limits (e.g. from
 * site settings) each time.
 */
public final class GuessLimiter {

    private static final int MAX_TRACKED_KEYS = 20_000;

    private final Supplier<Integer> failures;
    private final Supplier<Duration> window;
    private final Supplier<Duration> lock;
    private final Clock clock;
    private final FailureLock locks;

    public GuessLimiter(Supplier<Integer> failures, Supplier<Duration> lock) {
        this(failures, lock, lock);
    }

    /** One that counts within {@code window}, another time than it locks for. */
    public GuessLimiter(Supplier<Integer> failures, Supplier<Duration> window, Supplier<Duration> lock) {
        this(failures, window, lock, Clock.systemUTC());
    }

    GuessLimiter(Supplier<Integer> failures, Supplier<Duration> lock, Clock clock) {
        this(failures, lock, lock, clock);
    }

    GuessLimiter(Supplier<Integer> failures, Supplier<Duration> window, Supplier<Duration> lock, Clock clock) {
        this.failures = failures;
        this.window = window;
        this.lock = lock;
        this.clock = clock;
        this.locks = new FailureLock(window, MAX_TRACKED_KEYS, clock);
    }

    /** How long tries for the key stay refused; empty when they are not. */
    public Optional<Duration> lockRemaining(String key) {
        return locks.lockedUntil(hash(key)).map(until -> Duration.between(clock.instant(), until));
    }

    /** Counts a wrong try for the key. */
    public void recordFailure(String key) {
        int max = failures.get();
        locks.recordFailure(hash(key), max, new LoginLimits(window.get(), lock.get(), max, max, max));
    }

    /** Forgets the key's wrong tries after a right one (a lock stays until it ends). */
    public void recordSuccess(String key) {
        locks.reset(hash(key));
    }

    /** Forgets every count and lock, e.g. between tests. */
    public void clear() {
        locks.clear();
    }

    private static String hash(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
