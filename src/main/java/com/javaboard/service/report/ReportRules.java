package com.javaboard.service.report;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The rules against abusing reports (신고 남용 방지), site settings kept by administrators and shown on the report
 * policy page: false reports (허위신고) within some days limit reporting; a member reports only after some days and with
 * some points (when points are on); a few reports a day; the same member once within some days; and a member reported
 * by another cannot report for some days. A 0 turns a rule off. Also whether received messages may be reported.
 * Enforced by {@link ReportLimits}.
 */
@Component
public class ReportRules implements SiteSettingDefinitions {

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

    private record Rule(String key, int fallback, int max, String label) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(FALSE_LIMIT_KEY, 3, MAX_COUNT, "허위신고가 이 횟수가 되면 신고 제한(회, 0이면 제한 없음)"),
            new Rule(FALSE_DAYS_KEY, 90, MAX_DAYS, "허위신고를 세는 기간(일, 경고가 이 기간 뒤 만료)"),
            new Rule(MEMBER_DAYS_KEY, 0, MAX_DAYS, "가입하고 이 일수가 지나야 신고 가능(일, 0이면 바로)"),
            new Rule(MIN_POINTS_KEY, 0, MAX_POINTS, "포인트가 이만큼 있어야 신고 가능(포인트 시스템을 쓸 때, 0이면 제한 없음)"),
            new Rule(DAILY_LIMIT_KEY, 3, MAX_COUNT, "하루 신고 횟수(회, 0이면 제한 없음)"),
            new Rule(SAME_MEMBER_DAYS_KEY, 90, MAX_DAYS, "같은 회원은 이 기간에 한 번만 신고(일, 0이면 제한 없음)"),
            new Rule(REPORTED_DAYS_KEY, 7, MAX_DAYS, "다른 회원에게 신고받으면 이 기간 동안 신고 불가(일, 0이면 제한 없음)"));

    private final CachedSetting<Boolean> messages;
    private final Map<String, CachedSetting<Integer>> numbers = new LinkedHashMap<>();
    private final boolean defaultsOn;

    /**
     * @param defaultsOn whether a new database starts with the rules on (their defaults) or off (0); tests start them
     *                   off so reporting tests do not run into each other, and the rule tests turn them on
     */
    public ReportRules(SiteSettingRepository repository,
                       @Value("${javaboard.report.rules-cache-ttl:60s}") Duration cacheTtl,
                       @Value("${javaboard.report.rules-on-by-default:true}") boolean defaultsOn) {
        this.defaultsOn = defaultsOn;
        this.messages = new CachedSetting<>(repository, MESSAGES_KEY,
                value -> Optional.of(Boolean.parseBoolean(value.trim())), true, cacheTtl);
        for (var rule : RULES) {
            int fallback = fallback(rule);
            numbers.put(rule.key(), new CachedSetting<>(repository, rule.key(),
                    value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, rule.max(), fallback)),
                    fallback, cacheTtl));
        }
    }

    private int fallback(Rule rule) {
        // The period of false reports is not a rule by itself; it stays set.
        return defaultsOn || rule.key().equals(FALSE_DAYS_KEY) ? rule.fallback() : 0;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.REPORT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var list = new java.util.ArrayList<SiteSettingDefinition>();
        list.add(SiteSettingDefinition.bool(MESSAGES_KEY, true, "받은 쪽지 신고 허용"));
        for (var rule : RULES) {
            list.add(SiteSettingDefinition.number(rule.key(), fallback(rule), 0, rule.max(), rule.label(),
                    "0~" + rule.max() + " 사이의 정수여야 합니다."));
        }
        return List.copyOf(list);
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

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (MESSAGES_KEY.equals(event.key())) {
            messages.evict();
        }
        var number = numbers.get(event.key());
        if (number != null) {
            number.evict();
        }
    }
}
