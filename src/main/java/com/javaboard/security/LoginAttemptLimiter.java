package com.javaboard.security;

import com.javaboard.service.member.AccountLockService;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Stops password guessing for the sign-in pages, the app's sign-in and the SNS link password alike, with three limits counted
 * within the failure window that administrators set ({@link LoginLimitSettings}):
 * <ul>
 *   <li>per address and username: too many failures lock that username for that address only, so an attacker
 *       cannot lock the owner out from elsewhere (memory, per server);</li>
 *   <li>per address: too many failures on any usernames lock the address (memory, per server), which is kept in the
 *       throttling records ({@link RateLimitRecorder});</li>
 *   <li>per account: too many failures from all addresses together lock the account ({@code users.locked_until},
 *       see {@link AccountLockService}), against guessing spread over many addresses.</li>
 * </ul>
 * A lock lasts the set time, doubled for each further lock of the same key within a day ({@link LoginLimits}).
 * While any lock applies, attempts are refused even with the right password and are not counted again.
 */
@Component
public class LoginAttemptLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptLimiter.class);
    private static final int MAX_TRACKED_ADDRESSES = 10_000;
    private static final int MAX_TRACKED_PAIRS = 50_000;
    /** Usernames are far shorter; a longer typed name is cut so that it cannot take much memory as a key. */
    private static final int MAX_KEY_USERNAME = 64;

    private final AccountLockService accountLocks;
    private final Supplier<LoginLimits> settings;
    private final RateLimitRecorder recorder;
    private final Clock clock;
    private final FailureLock byIp;
    private final FailureLock byAccountAndIp;
    private final WindowedCounter accountStrikes;
    /** The latest limits read, used by the in-memory counters between reads and when the settings cannot be read. */
    private volatile LoginLimits last = new LoginLimits(Duration.ofMinutes(15), Duration.ofMinutes(15), 5, 20, 30);

    @Autowired
    public LoginAttemptLimiter(AccountLockService accountLocks, LoginLimitSettings settings, RateLimitRecorder recorder) {
        this(accountLocks, settings::current, recorder, Clock.systemUTC());
    }

    LoginAttemptLimiter(AccountLockService accountLocks, Supplier<LoginLimits> settings, RateLimitRecorder recorder, Clock clock) {
        this.recorder = recorder;
        this.accountLocks = accountLocks;
        this.settings = settings;
        this.clock = clock;
        this.byIp = new FailureLock(() -> last.window(), MAX_TRACKED_ADDRESSES, clock);
        this.byAccountAndIp = new FailureLock(() -> last.window(), MAX_TRACKED_PAIRS, clock);
        this.accountStrikes = new WindowedCounter(LoginLimits.STRIKE_MEMORY, MAX_TRACKED_PAIRS, clock);
    }

    /** Whether sign-in attempts for this username or from this address are refused for now. */
    public boolean isLocked(String username, String ipAddress) {
        return lockRemaining(username, ipAddress).isPresent();
    }

    /** {@link #lockRemaining} for an attempt being made: when it is refused, it is counted on the address's record. */
    public Optional<Duration> refusal(String username, String ipAddress) {
        var remaining = lockRemaining(username, ipAddress);
        if (remaining.isPresent() && byIp.lockedUntil(ipAddress).isPresent()) {
            recorder.refused(RateLimitArea.SIGN_IN, ipAddress, null);
        }
        return remaining;
    }

    /** How long sign-in attempts for this username from this address stay refused (the longest lock that applies). */
    public Optional<Duration> lockRemaining(String username, String ipAddress) {
        var now = clock.instant();
        return Stream.of(byIp.lockedUntil(ipAddress), byAccountAndIp.lockedUntil(pair(username, ipAddress)),
                        accountLockedUntil(username, now))
                .flatMap(Optional::stream)
                .max(Instant::compareTo)
                .map(until -> Duration.between(now, until));
    }

    private Optional<Instant> accountLockedUntil(String username, Instant now) {
        try {
            return accountLocks.lockedUntil(username, now);
        } catch (RuntimeException e) {
            // The password check that follows needs the database too and fails on its own.
            log.warn("Could not read the account lock", e);
            return Optional.empty();
        }
    }

    public void recordFailure(String username, String ipAddress) {
        var limits = limits();
        byIp.recordFailure(ipAddress, limits.perIp(), limits)
                .ifPresent(lock -> recorder.wentOver(RateLimitArea.SIGN_IN, ipAddress, null, lock));
        byAccountAndIp.recordFailure(pair(username, ipAddress), limits.perAccountAndIp(), limits);
        try {
            var now = clock.instant();
            var key = normalized(username);
            var until = now.plus(limits.lockFor(accountStrikes.count(key) + 1));
            if (accountLocks.recordFailure(username, limits.perAccount(), now.minus(limits.window()), now, until)) {
                accountStrikes.increment(key);
            }
        } catch (RuntimeException e) {
            log.warn("Could not count the failed sign-in", e);
        }
    }

    public void recordSuccess(String username, String ipAddress) {
        byAccountAndIp.reset(pair(username, ipAddress));
        try {
            accountLocks.recordSuccess(username);
        } catch (RuntimeException e) {
            log.warn("Could not clear the failed sign-in count", e);
        }
    }

    /**
     * What the sign-in page tells after a failure. Both counts per address go up for any typed name, so this shows nobody
     * whether the username exists; the count per account, which only an existing one has, is left out for that reason.
     */
    public Warning warning(String username, String ipAddress) {
        var limits = limits();
        var pair = pair(username, ipAddress);
        int here = byIp.triesLeft(ipAddress, limits.perIp());
        int onAccount = byAccountAndIp.triesLeft(pair, limits.perAccountAndIp());
        return new Warning(Math.min(here, onAccount), here < onAccount ? byIp.nextLock(ipAddress, limits)
                : byAccountAndIp.nextLock(pair, limits));
    }

    /**
     * How close an address is to being refused.
     *
     * @param triesLeft how many more failures refuse it, 0 when it already is
     * @param nextLock  how long the next refusal would last
     */
    public record Warning(int triesLeft, Duration nextLock) {
    }

    /**
     * When the latest lock of each username at some address ends, for those locked now (usernames as given). Only what
     * this server keeps in memory; an account's own lock is {@code users.locked_until}.
     */
    public Map<String, Instant> lockedAnywhere(Collection<String> usernames) {
        var asked = usernames.stream().collect(Collectors.toMap(LoginAttemptLimiter::normalized, Function.identity(), (a, b) -> a));
        var until = new HashMap<String, Instant>();
        byAccountAndIp.forEachLocked((key, end) -> {
            var username = asked.get(usernameOf(key));
            if (username != null) {
                until.merge(username, end, (a, b) -> a.isAfter(b) ? a : b);
            }
        });
        return until;
    }

    /**
     * The username's password was set again (through a mailed link or by an administrator), or an administrator let the
     * member in again: wrong guesses so far no longer count, from any address, so the right password signs in at once.
     * Limits of an address as a whole stay.
     */
    public void forget(String username) {
        var name = normalized(username);
        byAccountAndIp.resetAll(key -> usernameOf(key).equals(name));
        accountStrikes.reset(name);
        accountLocks.recordSuccess(username);
    }

    /** Forgets the in-memory counts and locks, e.g. between tests. Account locks stay in the database. */
    public void clear() {
        byIp.clear();
        byAccountAndIp.clear();
        accountStrikes.clear();
    }

    private LoginLimits limits() {
        try {
            last = settings.get();
        } catch (RuntimeException e) {
            log.warn("Could not read the sign-in limits; using the last ones", e);
        }
        return last;
    }

    private static String pair(String username, String ipAddress) {
        return ipAddress == null || username == null ? null : ipAddress + "|" + normalized(username);
    }

    /** The username of a {@link #pair}: an address holds no "|". */
    private static String usernameOf(String pair) {
        return pair.substring(pair.indexOf('|') + 1);
    }

    private static String normalized(String username) {
        if (username == null) {
            return null;
        }
        var key = username.strip().toLowerCase(Locale.ROOT);
        return key.length() > MAX_KEY_USERNAME ? key.substring(0, MAX_KEY_USERNAME) : key;
    }
}
