package com.javaboard.service.ratelimit;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.partition.RetainedLogs;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.AdminAlerts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records a client going over a request limit (스로틀링) in its own log ({@code rate_limit_logs}, apart from the
 * security log), once each time it goes over, in its own transaction and never throwing, so the refusal is answered
 * anyway. It also tells administrators at once ({@link AdminAlerts}, kind {@value #ALERT_KIND}, key {@code ip:<address>}):
 * the first time an address goes over, then at most once per {@value #ALERT_MINUTES_KEY} minutes per address, the next
 * alert saying how many more times it went over in between (kept in memory per server). The log is kept for
 * {@value #RETENTION_KEY} months ({@link RetainedLogs}).
 */
@Component
public class RateLimitRecorder implements SiteSettingDefinitions, RetainedLogs {

    public static final String ALERT_KIND = "RATE_LIMIT";
    public static final String ALERT_MINUTES_KEY = "security.rate_limit_alert_minutes";
    public static final String RETENTION_KEY = "log.rate_limit_retention_months";
    static final int DEFAULT_ALERT_MINUTES = 10;
    private static final int MAX_TRACKED = 10_000;
    private static final Logger log = LoggerFactory.getLogger(RateLimitRecorder.class);

    /** When an address was last alerted about, and how many times it went over since. */
    private record Alerted(Instant at, int since) {
    }

    private final RateLimitLogRepository logs;
    private final NewTransaction transaction;
    private final AdminAlerts alerts;
    private final CachedSetting<Integer> alertMinutes;
    private final Clock clock;
    private final ConcurrentHashMap<String, Alerted> alerted = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitRecorder(RateLimitLogRepository logs, NewTransaction transaction, AdminAlerts alerts,
                             SiteSettingRepository settings,
                             @Value("${javaboard.bot-block.cache-ttl:60s}") Duration ttl) {
        this(logs, transaction, alerts, settings, ttl, Clock.systemUTC());
    }

    RateLimitRecorder(RateLimitLogRepository logs, NewTransaction transaction, AdminAlerts alerts,
                      SiteSettingRepository settings, Duration ttl, Clock clock) {
        this.logs = logs;
        this.transaction = transaction;
        this.alerts = alerts;
        this.clock = clock;
        this.alertMinutes = new CachedSetting<>(settings, ALERT_MINUTES_KEY, value -> Optional.of(
                SiteSettingDefinition.clampedNumber(value, 0, 1440, DEFAULT_ALERT_MINUTES)), DEFAULT_ALERT_MINUTES, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(ALERT_MINUTES_KEY, DEFAULT_ALERT_MINUTES, 0, 1440,
                "요청 한도(앱·MCP, 보안 실패 기록)를 넘은 IP를 관리자에게 다시 알리기까지의 분 (0~1440). 처음 넘으면 바로 알리고, "
                        + "이 시간 안에 또 넘으면 횟수만 모아 다음 알림에 붙임. 0이면 넘을 때마다 알림",
                "다시 알리는 간격은 0~1440 사이의 정수로 입력하세요."));
    }

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(RETENTION_KEY, List.of("rate_limit_logs"), 12, 1,
                "스로틀링 기록(요청 한도를 넘은 IP, 보안 로그와 따로)을 보관할 개월 수 (1~120)"));
    }

    /** {@code ipAddress} (as member {@code userId}, or {@code null}) just went over a limit of {@code area}. */
    public void wentOver(RateLimitArea area, String ipAddress, Long userId) {
        if (ipAddress == null) {
            return;
        }
        try {
            transaction.run(() -> logs.save(new RateLimitLog(area, ipAddress, userId)));
        } catch (RuntimeException e) {
            log.error("Rate limit record of {} not saved: {}", area, e.getMessage());
        }
        alert(area, ipAddress, userId);
    }

    private void alert(RateLimitArea area, String ipAddress, Long userId) {
        var now = clock.instant();
        var window = Duration.ofMinutes(alertMinutes.get());
        if (alerted.size() >= MAX_TRACKED) {
            alerted.values().removeIf(entry -> !entry.at().plus(window).isAfter(now));
        }
        var previous = new Alerted[1];
        var entry = alerted.compute(ipAddress, (key, last) -> {
            previous[0] = last;
            if (last != null && last.at().plus(window).isAfter(now)) {
                return new Alerted(last.at(), last.since() + 1);
            }
            return new Alerted(now, 0);
        });
        if (!entry.at().equals(now)) {
            return;
        }
        int between = previous[0] == null ? 0 : previous[0].since();
        alerts.raise(ALERT_KIND, "ip:" + ipAddress, "요청 한도 초과: " + ipAddress,
                area.label() + " 한도를 넘었습니다" + (userId == null ? "" : " (회원 번호 " + userId + ")")
                        + (between > 0 ? ". 지난 알림 뒤 " + between + "번 더 넘었습니다." : ".")
                        + " 스로틀링 기록에서 확인하세요.");
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (ALERT_MINUTES_KEY.equals(event.key())) {
            alertMinutes.evict();
        }
    }
}
