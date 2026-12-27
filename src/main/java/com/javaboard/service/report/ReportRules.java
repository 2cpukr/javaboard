package com.javaboard.service.report;

import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rules against abusing reports (신고 남용 방지), site settings kept by administrators and shown on the report
 * policy page: false reports (허위신고) within some days limit reporting; a member reports only after some days and with
 * some points (when points are on); a few reports a day; the same member once within some days; and a member reported
 * by another cannot report for some days. A 0 turns a rule off. Also whether received messages may be reported.
 * Enforced by {@link ReportLimits}.
 */
@Component
public class ReportRules implements SiteSettingDefinitions, AppliedLimits {

    public static final String MESSAGES_KEY = "report.messages";
    public static final String FALSE_LIMIT_KEY = "report.false_limit";
    public static final String FALSE_DAYS_KEY = "report.false_days";
    public static final String MEMBER_DAYS_KEY = "report.member_days";
    public static final String MIN_POINTS_KEY = "report.min_points";
    public static final String DAILY_LIMIT_KEY = "report.daily_limit";
    public static final String SAME_MEMBER_DAYS_KEY = "report.same_member_days";
    public static final String REPORTED_DAYS_KEY = "report.reported_days";
    static final int MAX_DAYS = 3_650;
    static final int MAX_COUNT = 1_000;
    static final int MAX_POINTS = 10_000_000;
    private static final SiteSettingDefinition MESSAGES = SiteSettingDefinition.bool(MESSAGES_KEY, true,
            "받은 쪽지 신고 허용");

    private record Rule(String key, int fallback, int max, String label) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(FALSE_LIMIT_KEY, 3, MAX_COUNT, "관리자가 허위신고로 표시한 신고가 이 횟수가 되면 그 회원은 신고 불가(회, 0이면 제한 없음)"),
            new Rule(FALSE_DAYS_KEY, 90, MAX_DAYS, "허위신고를 세는 기간(일, 이 기간이 지난 허위신고는 세지 않음)"),
            new Rule(MEMBER_DAYS_KEY, 0, MAX_DAYS, "가입하고 이 일수가 지나야 신고 가능(일, 0이면 바로)"),
            new Rule(MIN_POINTS_KEY, 0, MAX_POINTS, "포인트가 이만큼 있어야 신고 가능(포인트 시스템을 쓸 때, 0이면 제한 없음)"),
            new Rule(DAILY_LIMIT_KEY, 3, MAX_COUNT, "회원 한 명이 하루에 신고할 수 있는 횟수(회, 0이면 제한 없음)"),
            new Rule(SAME_MEMBER_DAYS_KEY, 90, MAX_DAYS, "같은 회원은 이 기간에 한 번만 신고(일, 0이면 제한 없음)"),
            new Rule(REPORTED_DAYS_KEY, 7, MAX_DAYS, "다른 회원에게 신고받으면 이 기간 동안 신고 불가(일, 0이면 제한 없음)"));

    private final CachedSetting<Boolean> messages;
    private final Map<String, CachedSetting<Integer>> numbers = new LinkedHashMap<>();
    private final boolean defaultsOn;

    /**
     * @param defaultsOn whether a new database starts with the rules on (their defaults) or off (0); tests start them
     *                   off so reporting tests do not run into each other, and the rule tests turn them on
     */
    public ReportRules(SettingCache cache,
                       @Value("${javaboard.report.rules-on-by-default:true}") boolean defaultsOn) {
        this.defaultsOn = defaultsOn;
        this.messages = cache.flag(MESSAGES);
        for (var rule : RULES) {
            numbers.put(rule.key(), cache.number(setting(rule)));
        }
    }

    private NumberSetting setting(Rule rule) {
        // The period of false reports is not a rule by itself; it stays set.
        int fallback = defaultsOn || rule.key().equals(FALSE_DAYS_KEY) ? rule.fallback() : 0;
        return new NumberSetting(rule.key(), fallback, 0, rule.max());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.REPORT;
    }

    /** How long after signing up members may report is read with what else new members wait for. */
    @Override
    public String settingGroup(String key) {
        return MEMBER_DAYS_KEY.equals(key) ? SettingGroups.NEW_MEMBER : settingGroup();
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var list = new java.util.ArrayList<SiteSettingDefinition>();
        list.add(MESSAGES);
        for (var rule : RULES) {
            list.add(setting(rule).definition(rule.label(),
                    "0~" + rule.max() + " 사이의 정수여야 합니다."));
        }
        return List.copyOf(list);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.feature(170, "신고", "신고하기", AppliedLimit.PER_MEMBER,
                AppliedLimit.most("하루", dailyLimit(), "번"), AppliedLimit.UNTIL_TOMORROW, DAILY_LIMIT_KEY));
    }

    @Transactional(readOnly = true)
    public boolean messages() {
        return messages.get();
    }

    @Transactional(readOnly = true)
    public int falseLimit() { return number(FALSE_LIMIT_KEY); }

    @Transactional(readOnly = true)
    public int falseDays() { return number(FALSE_DAYS_KEY); }

    @Transactional(readOnly = true)
    public int memberDays() { return number(MEMBER_DAYS_KEY); }

    @Transactional(readOnly = true)
    public int minPoints() { return number(MIN_POINTS_KEY); }

    @Transactional(readOnly = true)
    public int dailyLimit() { return number(DAILY_LIMIT_KEY); }

    @Transactional(readOnly = true)
    public int sameMemberDays() { return number(SAME_MEMBER_DAYS_KEY); }

    @Transactional(readOnly = true)
    public int reportedDays() { return number(REPORTED_DAYS_KEY); }

    private int number(String key) {
        return numbers.get(key).get();
    }
}
