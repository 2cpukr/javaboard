package com.javaboard.service.posting;

import com.javaboard.service.settings.DurationText;
import com.javaboard.service.settings.SettingLines;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * At most {@code max} within {@code window}, typed as "1분 5" (one rule per line, see {@link DurationText}); several
 * rules apply together.
 */
public record RateRule(Duration window, int max) {

    public static final int MAX_RULES = 10;
    public static final int MAX_COUNT = 100_000;
    public static final Duration MAX_WINDOW = Duration.ofDays(30);
    public static final String INVALID = "한 줄에 '기간 개수'(예: 1분 5, 1일 20) 하나씩, 기간은 1초~30일(초·분·시간·일), 개수는 1~"
            + MAX_COUNT + ", " + MAX_RULES + "줄까지 입력하세요. 같은 기간은 한 번만 쓸 수 있습니다.";

    /** The rules typed, in order; empty when a line is not a rule, a window repeats or there are too many. */
    public static Optional<List<RateRule>> parse(String value) {
        var lines = SettingLines.parse(value, MAX_RULES, 30, line -> line).orElse(null);
        if (lines == null) {
            return Optional.empty();
        }
        var rules = new ArrayList<RateRule>();
        var windows = new HashSet<Duration>();
        for (var line : lines) {
            var rule = one(line).orElse(null);
            if (rule == null || !windows.add(rule.window())) {
                return Optional.empty();
            }
            rules.add(rule);
        }
        return Optional.of(List.copyOf(rules));
    }

    private static Optional<RateRule> one(String line) {
        int space = line.lastIndexOf(' ');
        if (space < 0) {
            return Optional.empty();
        }
        int max;
        try {
            max = Integer.parseInt(line.substring(space + 1));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
        return DurationText.parse(line.substring(0, space))
                .filter(window -> !window.isZero() && window.compareTo(MAX_WINDOW) <= 0)
                .filter(window -> max >= 1 && max <= MAX_COUNT)
                .map(window -> new RateRule(window, max));
    }

    /** The stored form of a list of rules. */
    public static String join(List<RateRule> rules) {
        return SettingLines.join(rules.stream().map(RateRule::text).toList());
    }

    /** Each rule as administrators read it, e.g. "1분 3,000번". */
    public static List<String> texts(List<RateRule> rules, String unit) {
        return rules.stream().map(rule -> DurationText.format(rule.window()) + " "
                + String.format("%,d", rule.max()) + unit).toList();
    }

    public String text() {
        return DurationText.format(window) + " " + max;
    }

    /** "1분에 5개". */
    public String sentence() {
        return DurationText.format(window) + "에 " + max + "개";
    }
}
