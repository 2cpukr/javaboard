package com.javaboard.security;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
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
 * A cooling time for an address with too many security failures (사용자 결정 2026-12-19): once it goes over the
 * per-minute cap of {@link SecurityFailureAuditor}, {@link IpBlockFilter} refuses all its requests outside the admin
 * area with 429 for {@value #MINUTES_KEY} minutes (0: off). Not an IP block: it ends by itself, so a shared address is
 * shut out only briefly; an administrator decides on a lasting block. Kept in memory per server.
 */
@Component
public class SecurityCooldown implements SiteSettingDefinitions {

    public static final String MINUTES_KEY = "security.failure_cooldown_minutes";
    static final int DEFAULT_MINUTES = 10;
    private static final int MAX_TRACKED = 50_000;

    private final CachedSetting<Integer> minutes;
    private final Clock clock;
    private final ConcurrentHashMap<String, Instant> until = new ConcurrentHashMap<>();

    @Autowired
    public SecurityCooldown(SiteSettingRepository settings, @Value("${javaboard.bot-block.cache-ttl:60s}") Duration ttl) {
        this(settings, ttl, Clock.systemUTC());
    }

    SecurityCooldown(SiteSettingRepository settings, Duration ttl, Clock clock) {
        this.clock = clock;
        this.minutes = new CachedSetting<>(settings, MINUTES_KEY, value -> Optional.of(
                SiteSettingDefinition.clampedNumber(value, 0, 1440, DEFAULT_MINUTES)), DEFAULT_MINUTES, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(MINUTES_KEY, DEFAULT_MINUTES, 0, 1440,
                "보안 실패(로그인 실패, 권한 없는 접근, 잘못된 링크, 봇 확인 실패)가 한 IP에서 1분 한도를 넘으면 그 IP의 요청을 "
                        + "모두 거절하는 분 (0~1440, 관리자 화면은 빼고). 시간이 지나면 저절로 풀림. 0이면 기록만 멈추고 막지 않음",
                "쿨링 타임은 0~1440 사이의 정수로 입력하세요."));
    }

    /** Starts the cooling time of {@code ipAddress} (nothing when it is off). */
    public void start(String ipAddress) {
        int set = minutes.get();
        if (ipAddress == null || set == 0) {
            return;
        }
        var now = clock.instant();
        if (until.size() >= MAX_TRACKED) {
            until.values().removeIf(time -> !now.isBefore(time));
        }
        until.put(ipAddress, now.plus(Duration.ofMinutes(set)));
    }

    /** How long {@code ipAddress} still cools down, if it does. */
    public Optional<Duration> remaining(String ipAddress) {
        var end = ipAddress == null ? null : until.get(ipAddress);
        if (end == null) {
            return Optional.empty();
        }
        var now = clock.instant();
        if (!now.isBefore(end)) {
            until.remove(ipAddress, end);
            return Optional.empty();
        }
        return Optional.of(Duration.between(now, end));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (MINUTES_KEY.equals(event.key())) {
            minutes.evict();
        }
    }
}
