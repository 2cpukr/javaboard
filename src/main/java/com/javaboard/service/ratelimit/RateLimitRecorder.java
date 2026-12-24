package com.javaboard.service.ratelimit;

import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.partition.RetainedLogs;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Records a client going over a request limit (스로틀링) in its own log ({@code rate_limit_logs}, apart from the
 * security log), once each time it goes over, in its own transaction and never throwing, so the refusal is answered
 * anyway. It also tells administrators at once ({@link AdminAlerts}, kind {@value #ALERT_KIND}, one alert per
 * {@link RateLimitArea}): the first time, then at most once per {@value #ALERT_MINUTES_KEY} minutes, the next alert
 * saying how many more times it happened in between (kept in memory per server). The address and the member are only in
 * the log, kept for {@value #RETENTION_KEY} months ({@link RetainedLogs}). One at a module's address goes to the module's
 * own records instead ({@link ModuleLogRouter}).
 */
@Component
public class RateLimitRecorder implements SiteSettingDefinitions, RetainedLogs, AdminAlertLinkSource {

    public static final String ALERT_KIND = "RATE_LIMIT";
    public static final String ALERT_MINUTES_KEY = "security.rate_limit_alert_minutes";
    public static final String RETENTION_KEY = "log.rate_limit_retention_months";
    private static final Logger log = LoggerFactory.getLogger(RateLimitRecorder.class);
    private static final NumberSetting ALERT_MINUTES = new NumberSetting(ALERT_MINUTES_KEY, 10,
            0, 1440);

    /** When a limit was last alerted about, and how many times one went over it since. */
    private record Alerted(Instant at, int since) {
    }

    private final RateLimitLogRepository logs;
    private final NewTransaction transaction;
    private final AdminAlerts alerts;
    private final ModuleLogRouter modules;
    private final CachedSetting<Integer> alertMinutes;
    private final Clock clock;
    private final Map<RateLimitArea, Alerted> alerted = new EnumMap<>(RateLimitArea.class);

    @Autowired
    public RateLimitRecorder(RateLimitLogRepository logs, NewTransaction transaction, AdminAlerts alerts,
                             SettingCache settings, ModuleLogRouter modules) {
        this(logs, transaction, alerts, settings, modules, Clock.systemUTC());
    }

    RateLimitRecorder(RateLimitLogRepository logs, NewTransaction transaction, AdminAlerts alerts,
                      SettingCache settings, ModuleLogRouter modules, Clock clock) {
        this.modules = modules;
        this.logs = logs;
        this.transaction = transaction;
        this.alerts = alerts;
        this.clock = clock;
        this.alertMinutes = settings.number(ALERT_MINUTES);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ALERT_MINUTES.definition(
                "스로틀링 조건(웹·앱·MCP, 보안 실패 기록)을 넘은 접속이 있다고 관리자에게 다시 알리기까지의 분 (0~1440). 조건 종류마다 처음 넘으면 바로 알리고, "
                        + "이 시간 안에 또 넘으면 횟수만 모아 다음 알림에 붙임. 0이면 넘을 때마다 알림",
                "다시 알리는 간격은 0~1440 사이의 정수로 입력하세요."));
    }

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(RETENTION_KEY, List.of("rate_limit_logs"), DEFAULT_MONTHS, EVIDENCE_MONTHS,
                "스로틀링 기록(스로틀링 조건을 넘은 IP, 보안 로그와 따로)을 보관할 개월 수 (12~120)"));
    }

    /** {@code ipAddress} (as member {@code userId}, or {@code null}) just went over a limit of {@code area}. */
    public void wentOver(RateLimitArea area, String ipAddress, Long userId) {
        if (ipAddress == null) {
            return;
        }
        var module = modules.current();
        if (module.isPresent()) {
            modules.write(module.get(), ModuleLogRecord.security(ModuleLogRecord.Kind.RATE_LIMIT, area.name(), area.label(),
                    true, null, userId, ipAddress, null));
            return;
        }
        try {
            transaction.run(() -> logs.save(new RateLimitLog(area, ipAddress, userId)));
        } catch (RuntimeException e) {
            log.error("Rate limit record of {} not saved: {}", area, e.getMessage());
        }
        alert(area);
    }

    private void alert(RateLimitArea area) {
        var now = clock.instant();
        var window = Duration.ofMinutes(alertMinutes.get());
        int between;
        synchronized (alerted) {
            var last = alerted.get(area);
            if (last != null && last.at().plus(window).isAfter(now)) {
                alerted.put(area, new Alerted(last.at(), last.since() + 1));
                return;
            }
            between = last == null ? 0 : last.since();
            alerted.put(area, new Alerted(now, 0));
        }
        alerts.raise(ALERT_KIND, "area:" + area.name(), "스로틀링 조건 초과: " + area.label(),
                area.label() + " 한도를 넘은 접속이 있습니다" + (between > 0 ? "(지난 알림 뒤 " + between + "번 더)" : "")
                        + ". 어떤 IP인지는 '스로틀링'에서 확인하세요.");
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(ALERT_KIND, RateLimitLogQueryService.MENU, "/admin/rate-limits", "스로틀링 보기"));
    }
}
