package com.javaboard.security;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.posting.RateRule;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * How many sign-up forms one address may submit (site setting {@code member.signup_limits}, group "회원", one
 * "기간 개수" rule per line, e.g. "1분 3"; empty for no limit). Every submission counts, refused ones too, since guessing
 * whether a username or email is taken is done by submitting. Counted in memory per server instance, like the
 * sign-in limits; a flood of distinct addresses beyond the tracked number is not counted.
 * Tests start without limits ({@code javaboard.member.default-signup-limits=false}).
 */
@Component
public class SignupLimit implements SiteSettingDefinitions {

    public static final String KEY = "member.signup_limits";
    public static final String DEFAULT_RULES = "1분 3\n1시간 10";
    public static final String TOO_MANY = "회원가입 요청이 너무 많습니다. 잠시 후 다시 시도하세요.";

    private static final int MAX_TRACKED_ADDRESSES = 10_000;

    private final CachedSetting<List<RateRule>> rules;
    private final String defaultRules;
    private final Clock clock;
    private final ConcurrentHashMap<Duration, WindowedCounter> counters = new ConcurrentHashMap<>();

    @Autowired
    public SignupLimit(SiteSettingRepository repository,
                       @Value("${javaboard.member.default-signup-limits:true}") boolean defaultLimits,
                       @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this(repository, defaultLimits ? DEFAULT_RULES : "", cacheTtl, Clock.systemUTC());
    }

    SignupLimit(SiteSettingRepository repository, String defaultRules, Duration cacheTtl, Clock clock) {
        this.defaultRules = defaultRules;
        this.rules = new CachedSetting<>(repository, KEY, RateRule::parse, RateRule.parse(defaultRules).orElseThrow(), cacheTtl);
        this.clock = clock;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", defaultRules,
                "IP마다 회원가입 제출 제한(한 줄에 '기간 개수', 예: 1분 3, 비우면 제한 없음)",
                value -> RateRule.parse(value).map(RateRule::join), RateRule.INVALID));
    }

    /** Counts one sign-up submission from the address; 429 when it goes over any rule. */
    public void count(String ipAddress) {
        var active = rules.get();
        var windows = active.stream().map(RateRule::window).collect(Collectors.toSet());
        counters.keySet().retainAll(windows);
        boolean over = false;
        for (var rule : active) {
            int submitted = counters.computeIfAbsent(rule.window(),
                    window -> new WindowedCounter(window, MAX_TRACKED_ADDRESSES, clock)).increment(ipAddress);
            over |= submitted > rule.max();
        }
        if (over) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, TOO_MANY);
        }
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            rules.evict();
        }
    }
}
