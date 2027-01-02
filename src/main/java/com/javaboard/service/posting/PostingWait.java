package com.javaboard.service.posting;

import java.time.Duration;
import java.time.Instant;

/**
 * Why a member may not write now and from when they may: told where writing starts (the 글쓰기 button, the comment box)
 * and when something written anyway is refused.
 *
 * @param until  the moment they may write (again)
 * @param reason the limit, e.g. "10분에 1개까지 쓸 수 있습니다."
 * @param when   from when, as told: "42초 뒤에", "16:45부터", "내일 09:10부터"
 * @param may    what they may do then: "다시 쓸 수 있습니다."
 */
public record PostingWait(Instant until, String reason, String when, String may) {

    /** One with no known end (too few points), looked at again within a day; {@code when} and {@code may} say how it stands. */
    public static PostingWait open(String reason, String when, String may) {
        return new PostingWait(Instant.now().plus(Duration.ofDays(1)), reason, when, may);
    }

    public String message() {
        return reason + " " + then();
    }

    /** From when they may, a sentence of its own: "16:45부터 다시 쓸 수 있습니다." */
    public String then() {
        return when + " " + may;
    }

    /** How long it still lasts, for the page that opens the box by itself; rounded up, so it never opens too early. */
    public long millisLeft() {
        return Math.max(0, Duration.between(Instant.now(), until).toMillis()) + 1;
    }
}
