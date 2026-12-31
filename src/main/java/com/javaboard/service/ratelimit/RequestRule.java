package com.javaboard.service.ratelimit;

import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.service.posting.RateRule;
import com.javaboard.service.settings.SettingLines;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One line of a request limit setting: at most so many requests within a while ({@link RateRule}, "1분 120"), and whether
 * administrators are told when a client goes over it (user decision 2026-12-28). A line that ends in {@value #SILENT}
 * ("1분 120 알림 없음") only refuses and is recorded; one without it is told of. The settings screen shows a check box per
 * line ({@value #TYPE}).
 */
public record RequestRule(RateRule rule, boolean alerts) {

    /** The value type of these settings: the screen edits them line by line (settings.js). */
    public static final String TYPE = SiteSettingRow.REQUEST_LIMITS;
    static final String SILENT = "알림 없음";
    public static final String INVALID = "기간은 1초~30일, 횟수는 1~" + RateRule.MAX_COUNT + "의 숫자로 적으세요. 같은 기간은 한 번만, 조건은 "
            + RateRule.MAX_RULES + "개까지 쓸 수 있습니다.";

    /** The lines typed, in order; empty when one is not a rule, a window repeats or there are too many. */
    public static Optional<List<RequestRule>> parse(String value) {
        var lines = SettingLines.parse(value, RateRule.MAX_RULES, 40, line -> line).orElse(null);
        if (lines == null) {
            return Optional.empty();
        }
        var parsed = new ArrayList<RequestRule>();
        for (var line : lines) {
            boolean silent = line.endsWith(SILENT);
            var rule = RateRule.parse(silent ? line.substring(0, line.length() - SILENT.length()) : line).orElse(List.of());
            if (rule.size() != 1 || parsed.stream().anyMatch(other -> other.rule().window().equals(rule.getFirst().window()))) {
                return Optional.empty();
            }
            parsed.add(new RequestRule(rule.getFirst(), !silent));
        }
        return Optional.of(List.copyOf(parsed));
    }

    /** The stored form of a list of lines. */
    public static String join(List<RequestRule> rules) {
        return SettingLines.join(rules.stream()
                .map(line -> line.alerts() ? line.rule().text() : line.rule().text() + " " + SILENT).toList());
    }
}
