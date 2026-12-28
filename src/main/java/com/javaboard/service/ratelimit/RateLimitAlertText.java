package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.settings.DurationText;

import java.time.Duration;

/**
 * What an alert about throttling says (user decision 2026-12-26): what was done already, that it ends by itself, and
 * whether an administrator has anything to do.
 */
final class RateLimitAlertText {

    /** From this many times within a day on, blocking the address is worth a look. */
    static final int REPEATED = 3;

    /** Held off this long, a client went over a limit of a day or so: it may be collecting the site's posts. */
    private static final Duration LONG = Duration.ofHours(1);

    private RateLimitAlertText() {
    }

    /** {@code block} is how long the address is held off, zero when it is not. */
    static String title(RateLimitArea area, Duration block) {
        var who = switch (area) {
            case WEB -> "너무 많이 요청한 IP";
            case APP -> "앱에서 너무 많이 요청한 IP";
            case MCP -> "MCP로 너무 많이 요청한 IP";
            case WEB_NOT_FOUND -> "없는 주소를 훑던 IP";
            case SECURITY_LOG -> "보안 실패가 많은 IP";
            case SIGN_IN -> "로그인 실패가 많은 IP";
        };
        if (block.isZero()) {
            return who + "가 있습니다";
        }
        var time = length(block);
        return area == RateLimitArea.SIGN_IN ? who + "의 로그인을 " + time + " 막았습니다" : who + "를 " + time + " 막았습니다";
    }

    /** Block minutes as they are; the rest of a window is no round number, so about how long ("잠시" within a minute). */
    private static String length(Duration block) {
        if (block.toMillis() % 60_000 == 0) {
            return DurationText.format(block) + " 동안";
        }
        if (block.toMinutes() < 1) {
            return "잠시";
        }
        return "약 " + (block.compareTo(LONG) < 0 ? block.toMinutes() + "분" : block.toHours() + "시간") + " 동안";
    }

    /**
     * {@code addresses} went over since the last alert, one of them {@code times} times within a day (the most of them).
     */
    static String message(RateLimitArea area, Duration block, int addresses, long times) {
        var text = new StringBuilder("IP ").append(addresses).append("개");
        if (times > 1) {
            text.append(", 24시간 동안 ").append(addresses > 1 ? "많게는 " : "").append(times).append("번째");
        } else if (addresses > 1) {
            text.append(", 각각 한 번");
        }
        text.append(". ");
        if (times >= REPEATED) {
            return text.append(block.isZero() ? "" : "저절로 풀립니다. ").append("되풀이되니 차단을 살펴보세요.").toString();
        }
        if (block.isZero()) {
            return text.append("막지 않고 기록만 했습니다.").toString();
        }
        if (block.compareTo(LONG) >= 0 && (area == RateLimitArea.WEB || area == RateLimitArea.APP || area == RateLimitArea.MCP)) {
            return text.append("저절로 풀립니다. 글을 긁어 가는 프로그램일 수 있으니 무엇을 열었는지 살펴보세요.").toString();
        }
        return text.append(area == RateLimitArea.SECURITY_LOG || area == RateLimitArea.SIGN_IN
                ? "저절로 풀립니다. 회원이 못 들어온다고 하면 그 회사·학교의 IP일 수 있습니다."
                : "저절로 풀리니 지금 할 일은 없습니다.").toString();
    }
}
