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
import com.javaboard.service.system.BlockAlertSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Records a client going over a request limit (스로틀링) in its own log ({@code rate_limit_logs}, apart from the
 * security log), once each time it goes over, in its own transaction and never throwing, so the refusal is answered
 * anyway. It also tells administrators at once ({@link AdminAlerts}, kind {@value #ALERT_KIND}, one alert per
 * {@link RateLimitArea}): the first time, then at most once per {@value #ALERT_MINUTES_KEY} minutes, the next alert
 * saying of how many addresses since (kept in memory per server) and how often ({@link RateLimitAlertText}). What the
 * client goes on asking for is counted on the record ({@link RefusedRequests}). The address and the member are only in the log, kept for {@value #RETENTION_KEY} months ({@link RetainedLogs}). One at a module's address goes to the module's
 * own records instead ({@link ModuleLogRouter}).
 */
@Component
public class RateLimitRecorder implements SiteSettingDefinitions, RetainedLogs, AdminAlertLinkSource, BlockAlertSource {

    public static final String ALERT_KIND = "RATE_LIMIT";
    /** What the key of an alert starts with, before the limit's name. */
    static final String ALERT_KEY = "area:";
    public static final String ALERT_MINUTES_KEY = "security.rate_limit_alert_minutes";
    public static final String RETENTION_KEY = "log.rate_limit_retention_months";
    private static final Logger log = LoggerFactory.getLogger(RateLimitRecorder.class);
    private static final NumberSetting ALERT_MINUTES = new NumberSetting(ALERT_MINUTES_KEY, 10,
            0, 1440);

    /** The most addresses remembered between two alerts of a limit. */
    private static final int MAX_ADDRESSES = 1_000;

    /** When a limit was last alerted about, and which addresses went over it since. */
    private record Alerted(Instant at, Set<String> since) {
    }

    private final RateLimitLogRepository logs;
    private final NewTransaction transaction;
    private final AdminAlerts alerts;
    private final ModuleLogRouter modules;
    private final RefusedRequests refusals;
    private final CachedSetting<Integer> alertMinutes;
    private final Clock clock;
    private final Map<RateLimitArea, Alerted> alerted = new EnumMap<>(RateLimitArea.class);

    @Autowired
    public RateLimitRecorder(RateLimitLogRepository logs, NewTransaction transaction, AdminAlerts alerts,
                             SettingCache settings, ModuleLogRouter modules, RefusedRequests refusals) {
        this(logs, transaction, alerts, settings, modules, refusals, Clock.systemUTC());
    }

    RateLimitRecorder(RateLimitLogRepository logs, NewTransaction transaction, AdminAlerts alerts,
                      SettingCache settings, ModuleLogRouter modules, RefusedRequests refusals, Clock clock) {
        this.refusals = refusals;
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
                "스로틀링 조건(웹·앱·MCP, 보안 실패, 로그인 실패)을 넘은 접속이 있다고 관리자에게 다시 알리기까지의 분 (0~1440). 조건 종류마다 처음 넘으면 바로 알리고(알림을 끈 조건은 빼고), "
                        + "이 시간 안에 또 넘으면 모아서 다음 알림에 알림. 0이면 넘을 때마다 알림",
                "다시 알리는 간격은 0~1440 사이의 정수로 입력하세요."));
    }

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(RETENTION_KEY, List.of("rate_limit_logs"), DEFAULT_MONTHS, EVIDENCE_MONTHS,
                "스로틀링 기록(스로틀링 조건을 넘은 IP, 보안 로그와 따로)을 보관할 개월 수 (12~120)"));
    }

    /**
     * {@code ipAddress} (as member {@code userId}, or {@code null}) just went over a limit of {@code area} and is refused
     * for {@code block} (zero: only recorded).
     */
    public void wentOver(RateLimitArea area, String ipAddress, Long userId, Duration block) {
        wentOver(area, ipAddress, userId, block, true);
    }

    /** The same; administrators are told only when {@code alerts} (a line of the limit without its check is only recorded). */
    public void wentOver(RateLimitArea area, String ipAddress, Long userId, Duration block, boolean alerts) {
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
            var samples = new RequestSamples(RequestSender.current());
            var first = samples.stored();
            refusals.start(transaction.get(() -> logs.save(
                    new RateLimitLog(area, ipAddress, userId, block, first.agent().kind(), first.agent().name(),
                            first.userAgents(), first.paths()))), samples);
        } catch (RuntimeException e) {
            log.error("Rate limit record of {} not saved: {}", area, e.getMessage());
        }
        if (alerts) {
            alert(area, ipAddress, block);
        }
    }

    /** A request was refused because its client went over a limit of {@code area} before. */
    public void refused(RateLimitArea area, String ipAddress, Long userId) {
        refused(area, ipAddress, userId, RequestSender.current());
    }

    /** The same where the request is not yet the thread's (a filter before the application's own). */
    public void refused(RateLimitArea area, String ipAddress, Long userId, RequestSender request) {
        if (ipAddress != null) {
            refusals.add(area, ipAddress, userId, request);
        }
    }

    private void alert(RateLimitArea area, String ipAddress, Duration block) {
        var now = clock.instant();
        var window = Duration.ofMinutes(alertMinutes.get());
        var addresses = new HashSet<String>();
        addresses.add(ipAddress);
        synchronized (alerted) {
            var last = alerted.get(area);
            if (last != null && last.at().plus(window).isAfter(now)) {
                if (last.since().size() < MAX_ADDRESSES) {
                    last.since().add(ipAddress);
                }
                return;
            }
            if (last != null) {
                addresses.addAll(last.since());
            }
            alerted.put(area, new Alerted(now, new HashSet<>()));
        }
        alerts.raise(ALERT_KIND, ALERT_KEY + area.name(), RateLimitAlertText.title(area, block),
                RateLimitAlertText.message(area, block, addresses.size(), mostTimes(addresses, now)));
    }

    /** How many times one of the addresses went over a limit within a day, the most of them. */
    private long mostTimes(Set<String> addresses, Instant now) {
        try {
            return logs.timesOfEach(addresses, now.minus(Duration.ofDays(1))).stream().findFirst().orElse(1L);
        } catch (RuntimeException e) {
            log.warn("Could not count the rate limit records: {}", e.getMessage());
            return 1;
        }
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(ALERT_KIND, RateLimitLogQueryService.MENU,
                RateLimitLogQueryService.PATH + "?alert=" + AdminAlertLink.ID, "스로틀링 보기"));
    }

    @Override
    public Set<String> blockAlertKinds() {
        return Set.of(ALERT_KIND);
    }
}
