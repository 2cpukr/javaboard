package com.javaboard.service.emergency;

import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.posting.RateRule;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 스로틀링 급증: clients went over request limits (the 스로틀링 기록, {@code rate_limit_logs}, all servers together) at least
 * as often as one of the rules {@value #RULES_KEY} says ("1분 5", "10분 20": 5 times within a minute, 20 within ten
 * minutes). Checked every {@code javaboard.emergency.rate-check-interval} (60s) when someone chose this kind. One rule
 * is sent at most once per {@value #REPEAT_KEY} minutes (or its own window when longer), so a long attack does not
 * flood the recipients.
 */
@Component
public class RateLimitBurstAlert implements EmergencyAlertKind, SiteSettingDefinitions {

    public static final String ID = "RATE_LIMIT_BURST";
    public static final String RULES_KEY = "alert.rate_limit_rules";
    public static final String REPEAT_KEY = "alert.rate_limit_repeat_minutes";
    static final String DEFAULT_RULES = "1분 5\n10분 20";
    static final int DEFAULT_REPEAT = 30;
    static final int MAX_REPEAT = 1440;

    private final EmergencyAlerts alerts;
    private final RateLimitLogRepository logs;
    private final CachedSetting<List<RateRule>> rules;
    private final CachedSetting<Integer> repeat;
    private final boolean scheduled;

    public RateLimitBurstAlert(EmergencyAlerts alerts, RateLimitLogRepository logs, SiteSettingRepository settings,
                               @Value("${javaboard.emergency.settings-cache-ttl:60s}") Duration ttl,
                               @Value("${javaboard.emergency.scheduled:true}") boolean scheduled) {
        this.alerts = alerts;
        this.logs = logs;
        this.scheduled = scheduled;
        this.rules = new CachedSetting<>(settings, RULES_KEY, RateRule::parse, RateRule.parse(DEFAULT_RULES).orElseThrow(), ttl);
        this.repeat = new CachedSetting<>(settings, REPEAT_KEY, value -> Optional.of(
                SiteSettingDefinition.clampedNumber(value, 1, MAX_REPEAT, DEFAULT_REPEAT)), DEFAULT_REPEAT, ttl);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "스로틀링 급증";
    }

    @Override
    public String description() {
        return "정한 시간 안에 요청 한도 초과(스로틀링)가 정한 횟수 이상 생겼을 때.";
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ALERT;
    }

    @Override
    public String settingsPage() {
        return "/admin/emergency-alerts";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(RULES_KEY, "STRING", DEFAULT_RULES,
                        "스로틀링 급증 긴급 알림 조건: 한 줄에 '기간 횟수'(예: 1분 5, 10분 20), 그 기간 안에 요청 한도 초과가 그 횟수 이상이면 알림. 비우면 보내지 않음",
                        value -> value == null || value.isBlank() ? Optional.of("") : RateRule.parse(value).map(RateRule::join),
                        RateRule.INVALID),
                SiteSettingDefinition.number(REPEAT_KEY, DEFAULT_REPEAT, 1, MAX_REPEAT,
                        "스로틀링 급증 알림을 같은 조건으로 다시 보내기까지의 분 (1~1440, 조건의 기간이 더 길면 그 기간)",
                        "다시 보내는 간격은 1~1440 사이의 정수(분)로 입력하세요."));
    }

    @JobLabel("스로틀링 급증 알림 확인")
    @Scheduled(fixedDelayString = "${javaboard.emergency.rate-check-interval:60s}",
            initialDelayString = "${javaboard.emergency.rate-check-interval:60s}")
    @Transactional(readOnly = true)
    public void scheduledCheck() {
        if (scheduled) {
            check(Instant.now());
        }
    }

    /** Sends for each rule that is met at {@code now} and was not sent for in its repeat window. */
    @Transactional(readOnly = true)
    public void check(Instant now) {
        var current = rules.get();
        if (current.isEmpty() || !alerts.anyReceives(ID)) {
            return;
        }
        var gap = Duration.ofMinutes(repeat.get());
        for (var rule : current) {
            long count = logs.countByCreatedAtGreaterThanEqual(now.minus(rule.window()));
            if (count < rule.max()) {
                continue;
            }
            var bucket = rule.window().compareTo(gap) > 0 ? rule.window() : gap;
            alerts.send(ID, "rate:" + rule.text() + ":" + now.getEpochSecond() / bucket.getSeconds(),
                    "스로틀링 급증 (" + rule.text().replace(" ", " 안에 ") + "회 이상)",
                    "최근 " + rule.text().split(" ")[0] + " 동안 요청 한도 초과가 " + count + "번 있었습니다. 관리자 화면 '스로틀링 기록'에서 IP를 확인하세요.");
        }
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (RULES_KEY.equals(event.key())) {
            rules.evict();
        }
        if (REPEAT_KEY.equals(event.key())) {
            repeat.evict();
        }
    }
}
