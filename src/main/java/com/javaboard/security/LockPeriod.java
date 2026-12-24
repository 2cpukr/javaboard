package com.javaboard.security;

import java.time.Duration;
import java.util.Optional;

/**
 * The message for a sign-in refused after too many failures ({@link LoginAttemptLimiter}), with the time left, and the
 * warning just before that. The login pages read the numbers from {@code ?error=locked&minutes=N} and
 * {@code ?error=true&left=N&minutes=N}: only whole numbers within the limits are used ({@link LoginLimits#MAX_LOCK}), so
 * the address cannot put other text on the page.
 */
public final class LockPeriod {

    /** The member login page warns when this many failures or fewer are left. */
    static final int WARN_AT = 2;
    static final String GENERAL = "로그인 오류가 과도하게 발생하여 로그인이 잠시 차단되었습니다. 잠시 후 다시 시도하세요.";

    private LockPeriod() {
    }

    /** Whole minutes left, rounded up (at least 1). */
    public static long minutes(Duration remaining) {
        return Math.max(1, (remaining.toSeconds() + 59) / 60);
    }

    public static String message(Duration remaining) {
        return message(minutes(remaining));
    }

    /** The message for the {@code minutes} request parameter of the login pages. */
    public static String message(String minutes) {
        return message(number(minutes));
    }

    /** "1번 더 틀리면 15분 동안 로그인할 수 없습니다." for these request parameters of the login page, otherwise nothing. */
    public static Optional<String> warning(String left, String minutes) {
        long tries = number(left);
        long lock = number(minutes);
        return tries < 1 || tries > WARN_AT || !valid(lock) ? Optional.empty()
                : Optional.of(tries + "번 더 틀리면 " + describe(lock) + " 동안 로그인할 수 없습니다.");
    }

    /** The whole number typed in the address, 0 for anything else. */
    private static long number(String value) {
        try {
            return Long.parseLong(value == null ? "" : value.strip());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static boolean valid(long minutes) {
        return minutes >= 1 && minutes <= LoginLimits.MAX_LOCK.toMinutes();
    }

    private static String message(long minutes) {
        if (!valid(minutes)) {
            return GENERAL;
        }
        return "로그인 오류가 과도하게 발생하여 " + describe(minutes) + " 동안 로그인이 차단되었습니다. 잠시 후 다시 시도하세요.";
    }

    /** "15분", "2시간", "1시간 30분". */
    static String describe(long minutes) {
        long hours = minutes / 60;
        long rest = minutes % 60;
        if (hours == 0) {
            return rest + "분";
        }
        return rest == 0 ? hours + "시간" : hours + "시간 " + rest + "분";
    }
}
