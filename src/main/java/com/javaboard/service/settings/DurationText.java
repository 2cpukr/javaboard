package com.javaboard.service.settings;

import java.time.Duration;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A length of time as administrators type it in settings: a whole number and a unit — 초, 분, 시간 or 일 (e.g.
 * "30분", "1 일"); "0" alone is no time.
 */
public final class DurationText {

    public static final Duration MAX = Duration.ofDays(365);
    public static final String INVALID = "기간은 0 또는 숫자와 단위(초·분·시간·일, 예: 30분, 1일)로 365일까지 입력하세요.";
    private static final Pattern TEXT = Pattern.compile("(\\d{1,6})\\s*(초|분|시간|일)");

    private DurationText() {
    }

    /** The time typed, at most {@link #MAX}; empty when it is not a number and a unit (or "0"). */
    public static Optional<Duration> parse(String value) {
        var text = value == null ? "" : value.strip();
        if (text.equals("0")) {
            return Optional.of(Duration.ZERO);
        }
        var matcher = TEXT.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        long amount = Long.parseLong(matcher.group(1));
        var duration = switch (matcher.group(2)) {
            case "초" -> Duration.ofSeconds(amount);
            case "분" -> Duration.ofMinutes(amount);
            case "시간" -> Duration.ofHours(amount);
            default -> Duration.ofDays(amount);
        };
        return duration.compareTo(MAX) > 0 ? Optional.empty() : Optional.of(duration);
    }

    /** A system setting holding a length of time ("0" by default), stored in {@link #format}. */
    public static SiteSettingDefinition setting(String key, String description) {
        return setting(key, description, Duration.ZERO);
    }

    /** {@link #setting(String, String)} with a time of its own to start with. */
    public static SiteSettingDefinition setting(String key, String description, Duration byDefault) {
        return new SiteSettingDefinition(key, "STRING", format(byDefault), description,
                value -> parse(value).map(DurationText::format), INVALID);
    }

    /** The stored form: the largest whole unit ("90분" stays "90분", "60분" becomes "1시간"); "0" for no time. */
    public static String format(Duration duration) {
        long seconds = duration.toSeconds();
        if (seconds == 0) {
            return "0";
        }
        if (seconds % 86_400 == 0) {
            return seconds / 86_400 + "일";
        }
        if (seconds % 3_600 == 0) {
            return seconds / 3_600 + "시간";
        }
        return seconds % 60 == 0 ? seconds / 60 + "분" : seconds + "초";
    }

    /** The stored form as the subject of a sentence: "30일이", "1시간이", "45초가". */
    public static String subject(Duration duration) {
        var text = format(duration);
        return text + (text.endsWith("초") ? "가" : "이");
    }
}
