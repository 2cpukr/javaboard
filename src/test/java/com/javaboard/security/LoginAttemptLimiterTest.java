package com.javaboard.security;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.member.AccountLockService;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LoginAttemptLimiterTest {

    private static final String ATTACKER = "203.0.113.7";
    private static final String OWNER = "198.51.100.1";

    private final MutableClock clock = new MutableClock();
    private final AccountLockService accountLocks = mock(AccountLockService.class);
    private final RateLimitRecorder recorder = mock(RateLimitRecorder.class);
    private LoginLimits limits = new LoginLimits(Duration.ofMinutes(10), Duration.ofMinutes(15), 3, 5, 8);
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(accountLocks, () -> limits, recorder, clock);

    {
        when(accountLocks.lockedUntil(any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void failuresOnOneUsernameLockItOnlyForThatAddress() {
        for (int i = 0; i < 2; i++) {
            limiter.recordFailure("victim", ATTACKER);
        }
        assertThat(limiter.isLocked("victim", ATTACKER)).isFalse();
        limiter.recordFailure("Victim", ATTACKER);  // usernames are compared without case
        assertThat(limiter.lockRemaining("victim", ATTACKER)).hasValue(Duration.ofMinutes(15));
        // The owner signs in from elsewhere, and the attacker can still try other usernames until the address limit.
        assertThat(limiter.isLocked("victim", OWNER)).isFalse();
        assertThat(limiter.isLocked("someone", ATTACKER)).isFalse();

        clock.advance(Duration.ofMinutes(15));
        assertThat(limiter.isLocked("victim", ATTACKER)).isFalse();
    }

    @Test
    void tooManyFailuresFromOneAddressLockEveryUsernameFromIt() {
        for (int i = 0; i < 4; i++) {
            limiter.recordFailure("user" + i, ATTACKER);
        }
        assertThat(limiter.isLocked("anyone", ATTACKER)).isFalse();
        limiter.recordFailure("user4", ATTACKER);
        assertThat(limiter.isLocked("anyone", ATTACKER)).isTrue();
        assertThat(limiter.isLocked("anyone", OWNER)).isFalse();
    }

    @Test
    void theLatestLockOfEachUsernameIsToldWhereverItWasTyped() {
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("victim", ATTACKER);
        }
        clock.advance(Duration.ofMinutes(5));
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("Victim", OWNER);
        }
        limiter.recordFailure("someone", OWNER);
        assertThat(limiter.lockedAnywhere(java.util.List.of("victim", "someone")))
                .containsOnlyKeys("victim").containsEntry("victim", clock.instant().plus(Duration.ofMinutes(15)));
        assertThat(limiter.lockedAnywhere(java.util.List.of("someone"))).isEmpty();
        clock.advance(Duration.ofMinutes(15));
        assertThat(limiter.lockedAnywhere(java.util.List.of("victim"))).isEmpty();
    }

    @Test
    void failuresOutsideTheWindowAreNotCounted() {
        limiter.recordFailure("slow", ATTACKER);
        limiter.recordFailure("slow", ATTACKER);
        clock.advance(Duration.ofMinutes(10));
        limiter.recordFailure("slow", ATTACKER);
        assertThat(limiter.isLocked("slow", ATTACKER)).isFalse();
    }

    @Test
    void eachFurtherLockWithinADayLastsTwiceAsLongUpToADay() {
        var expected = new Duration[]{Duration.ofMinutes(15), Duration.ofMinutes(30), Duration.ofMinutes(60)};
        for (var lock : expected) {
            for (int i = 0; i < 3; i++) {
                limiter.recordFailure("again", ATTACKER);
            }
            assertThat(limiter.lockRemaining("again", ATTACKER)).hasValue(lock);
            clock.advance(lock);
        }
        assertThat(limits.lockFor(20)).isEqualTo(LoginLimits.MAX_LOCK);

        // A day after the first lock the strikes are forgotten.
        clock.advance(Duration.ofHours(24));
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("again", ATTACKER);
        }
        assertThat(limiter.lockRemaining("again", ATTACKER)).hasValue(Duration.ofMinutes(15));
    }

    @Test
    void aSuccessForgetsTheAddressFailuresOnThatUsername() {
        limiter.recordFailure("owner", OWNER);
        limiter.recordFailure("owner", OWNER);
        limiter.recordSuccess("owner", OWNER);
        limiter.recordFailure("owner", OWNER);
        assertThat(limiter.isLocked("owner", OWNER)).isFalse();
        verify(accountLocks).recordSuccess("owner");
    }

    @Test
    void theWarningCountsDownToTheNextLockWhicheverLimitComesFirst() {
        limiter.recordFailure("typed", ATTACKER);
        assertThat(limiter.warning("Typed", ATTACKER)).isEqualTo(new LoginAttemptLimiter.Warning(2, Duration.ofMinutes(15)));
        limiter.recordFailure("typed", ATTACKER);
        assertThat(limiter.warning("typed", ATTACKER).triesLeft()).isEqualTo(1);
        assertThat(limiter.warning("typed", OWNER).triesLeft()).as("each address by itself").isEqualTo(3);
        limiter.recordFailure("typed", ATTACKER);
        assertThat(limiter.warning("typed", ATTACKER).triesLeft()).as("locked").isZero();

        // Three failures from this address so far, and the fifth on any name locks it: nearer than the name's own limit.
        limiter.recordFailure("other", ATTACKER);
        assertThat(limiter.warning("another", ATTACKER).triesLeft()).isEqualTo(1);

        clock.advance(Duration.ofMinutes(15));
        limiter.recordFailure("typed", ATTACKER);
        assertThat(limiter.warning("typed", ATTACKER)).as("the second lock within a day lasts twice as long")
                .isEqualTo(new LoginAttemptLimiter.Warning(2, Duration.ofMinutes(30)));
    }

    @Test
    void aNewPasswordLiftsTheLocksOnItsUsernameFromEveryAddressAndNoOthers() {
        for (var address : new String[]{OWNER, ATTACKER}) {
            for (int i = 0; i < 3; i++) {
                limiter.recordFailure("forgetful", address);
            }
        }
        limiter.recordFailure("forgetful2", OWNER);
        limiter.forget("Forgetful");
        verify(accountLocks).recordSuccess("Forgetful");
        assertThat(limiter.isLocked("forgetful", OWNER)).isFalse();
        assertThat(limiter.isLocked("forgetful", ATTACKER)).isFalse();
        assertThat(limiter.warning("forgetful2", OWNER).triesLeft()).as("another username keeps its count").isEqualTo(1);
        // The strikes are gone too: the next lock is a first one.
        assertThat(limiter.warning("forgetful", ATTACKER).nextLock()).isEqualTo(Duration.ofMinutes(15));
        // What the address did as a whole stays: two more failures from it, on any username, lock it.
        limiter.recordFailure("forgetful", ATTACKER);
        assertThat(limiter.warning("anyone", ATTACKER).triesLeft()).isEqualTo(1);
        limiter.recordFailure("anyone", ATTACKER);
        assertThat(limiter.isLocked("forgetful", ATTACKER)).isTrue();
    }

    @Test
    void accountFailuresFromEveryAddressAreCountedInTheDatabaseWithTheWindowAndLockEnd() {
        var now = clock.instant();
        limiter.recordFailure("admin", ATTACKER);
        verify(accountLocks).recordFailure("admin", 8, now.minus(Duration.ofMinutes(10)), now,
                now.plus(Duration.ofMinutes(15)));

        // The second account lock within a day lasts twice as long.
        when(accountLocks.recordFailure(eq("admin"), anyInt(), any(), any(), any())).thenReturn(true);
        limiter.recordFailure("admin", OWNER);
        limiter.recordFailure("admin", "192.0.2.9");
        verify(accountLocks).recordFailure("admin", 8, now.minus(Duration.ofMinutes(10)), now,
                now.plus(Duration.ofMinutes(30)));

        var until = Instant.parse("2026-12-04T01:00:00Z");
        when(accountLocks.lockedUntil("admin", clock.instant())).thenReturn(Optional.of(until));
        assertThat(limiter.lockRemaining("admin", OWNER)).hasValue(Duration.between(clock.instant(), until));
    }

    @Test
    void changedSettingsApplyAtOnce() {
        limits = new LoginLimits(Duration.ofMinutes(10), Duration.ofMinutes(5), 2, 5, 8);
        limiter.recordFailure("quick", ATTACKER);
        limiter.recordFailure("quick", ATTACKER);
        assertThat(limiter.lockRemaining("quick", ATTACKER)).hasValue(Duration.ofMinutes(5));
    }

    @Test
    void aDatabaseOrSettingsErrorDoesNotTurnIntoAServerError() {
        when(accountLocks.lockedUntil(any(), any())).thenThrow(new IllegalStateException("database unavailable"));
        doThrow(new IllegalStateException("database unavailable")).when(accountLocks)
                .recordFailure(any(), anyInt(), any(), any(), any());
        assertThat(limiter.isLocked("admin", ATTACKER)).isFalse();
        limiter.recordFailure("admin", ATTACKER);

        var broken = new LoginAttemptLimiter(accountLocks, () -> {
            throw new IllegalStateException("settings unavailable");
        }, recorder, clock);
        broken.recordFailure("admin", ATTACKER);
    }

    /** Only the lock of a whole address is a throttling record: once when it starts, and each attempt it refuses. */
    @Test
    void theLockOfAnAddressIsRecordedOnceAndItsRefusalsAreCounted() {
        limiter.recordFailure("one", ATTACKER);
        limiter.recordFailure("one", ATTACKER);
        limiter.recordFailure("one", ATTACKER);
        assertThat(limiter.refusal("one", ATTACKER)).isPresent();
        verifyNoInteractions(recorder);

        limiter.recordFailure("two", ATTACKER);
        limiter.recordFailure("three", ATTACKER);
        limiter.recordFailure("four", ATTACKER);
        verify(recorder, times(1)).wentOver(RateLimitArea.SIGN_IN, ATTACKER, null, Duration.ofMinutes(15));

        assertThat(limiter.refusal("anyone", ATTACKER)).isPresent();
        assertThat(limiter.refusal("anyone", OWNER)).isEmpty();
        verify(recorder, times(1)).refused(RateLimitArea.SIGN_IN, ATTACKER, null);
    }

    @Test
    void theLockMessageShowsTheTimeLeftAndIgnoresOtherText() {
        assertThat(LockPeriod.message("15")).contains("15분 동안 로그인이 차단되었습니다.");
        assertThat(LockPeriod.message("90")).contains("1시간 30분 동안");
        assertThat(LockPeriod.message("1440")).contains("24시간 동안");
        assertThat(LockPeriod.message(Duration.ofSeconds(61))).contains("2분 동안");
        for (var invalid : new String[]{null, "", "0", "1441", "다른 문구"}) {
            assertThat(LockPeriod.message(invalid)).isEqualTo(LockPeriod.GENERAL);
        }
    }

    @Test
    void theWarningBeforeALockIsShownForTheLastTriesOnlyAndIgnoresOtherText() {
        assertThat(LockPeriod.warning("2", "15")).hasValue("2번 더 틀리면 15분 동안 로그인할 수 없습니다.");
        assertThat(LockPeriod.warning("1", "90")).hasValue("1번 더 틀리면 1시간 30분 동안 로그인할 수 없습니다.");
        for (var invalid : new String[]{null, "", "0", "3", "-1", "다른 문구"}) {
            assertThat(LockPeriod.warning(invalid, "15")).isEmpty();
        }
        for (var invalid : new String[]{null, "", "0", "1441", "다른 문구"}) {
            assertThat(LockPeriod.warning("1", invalid)).isEmpty();
        }
    }

    @Test
    void theCounterStopsTrackingNewKeysWhenFullButKeepsExistingCounts() {
        var counter = new WindowedCounter(Duration.ofMinutes(1), 2, clock);
        assertThat(counter.increment("a")).isEqualTo(1);
        assertThat(counter.increment("b")).isEqualTo(1);
        assertThat(counter.increment("c")).isZero();
        assertThat(counter.increment("a")).isEqualTo(2);

        clock.advance(Duration.ofMinutes(1));
        assertThat(counter.increment("c")).isEqualTo(1);
    }
}
