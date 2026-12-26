package com.javaboard.security;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DurationText;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The sign-in failure limits ({@link LoginLimits}) as site settings {@code login.*}, edited on the generic settings
 * screen (checked and audited like any setting). The values a new database starts with come from
 * {@code javaboard.security.login.default-*}, so tests, which all sign in from 127.0.0.1, can start far higher.
 */
@Component
public class LoginLimitSettings implements SiteSettingDefinitions, AppliedLimits {

    public static final String WINDOW_KEY = "login.failure_window_minutes";
    public static final String LOCK_KEY = "login.lock_minutes";
    public static final String PER_ACCOUNT_AND_IP_KEY = "login.max_failures_per_account_ip";
    public static final String PER_IP_KEY = "login.max_failures_per_ip";
    public static final String PER_ACCOUNT_KEY = "login.max_failures_per_account";

    private record Limit(NumberSetting number, String description, String name) {

        /** The default comes from the server's settings, so one outside the range is brought into it. */
        Limit(String key, int defaultValue, int min, int max, String description, String name) {
            this(new NumberSetting(key, Math.clamp(defaultValue, min, max), min, max), description, name);
        }

        SiteSettingDefinition definition() {
            var range = number.min() + "~" + number.max();
            return number.definition(description + " (" + range + ")", name + " 값은 " + range + " 사이의 정수여야 합니다.");
        }
    }

    private final List<Limit> limits;
    private final Map<String, CachedSetting<Integer>> values = new LinkedHashMap<>();

    public LoginLimitSettings(SettingCache cache,
                              @Value("${javaboard.security.login.default-failure-window-minutes:15}") int window,
                              @Value("${javaboard.security.login.default-lock-minutes:15}") int lock,
                              @Value("${javaboard.security.login.default-max-failures-per-account-ip:5}") int perAccountAndIp,
                              @Value("${javaboard.security.login.default-max-failures-per-ip:20}") int perIp,
                              @Value("${javaboard.security.login.default-max-failures-per-account:30}") int perAccount) {
        this.limits = List.of(
                new Limit(WINDOW_KEY, window, 1, 1440, "로그인 실패를 세는 시간(분): 이 시간 안의 실패 횟수로 차단을 정함", "실패를 세는 시간"),
                new Limit(LOCK_KEY, lock, 1, 1440,
                        "로그인 실패가 과도할 때 로그인을 차단하는 시간(분): 24시간 안에 다시 차단되면 두 배씩 늘어 최대 24시간", "차단 시간"),
                new Limit(PER_ACCOUNT_AND_IP_KEY, perAccountAndIp, 2, 1000,
                        "한 IP가 한 아이디로 실패할 수 있는 횟수: 넘으면 그 IP에서 그 아이디만 차단(본인은 다른 곳에서 로그인 가능)",
                        "IP·아이디별 실패 횟수"),
                new Limit(PER_IP_KEY, perIp, 5, 100000, "한 IP가 여러 아이디로 실패할 수 있는 횟수: 넘으면 그 IP의 로그인 차단",
                        "IP별 실패 횟수"),
                new Limit(PER_ACCOUNT_KEY, perAccount, 5, 100000,
                        "여러 IP에서 한 아이디로 실패할 수 있는 횟수(분산 공격): 넘으면 그 아이디의 로그인 차단", "아이디별 실패 횟수"));
        for (var limit : limits) {
            values.put(limit.number().key(), cache.number(limit.number()));
        }
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return limits.stream().map(Limit::definition).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        var now = current();
        var window = DurationText.format(now.window());
        var lock = DurationText.format(now.lock()) + " 차단(다시 걸리면 두 배, 최대 24시간)";
        var counted = "비밀번호·2단계 인증 실패";
        return List.of(
                AppliedLimit.feature(110, "로그인", counted, "한 IP의 한 아이디",
                        AppliedLimit.most(window, now.perAccountAndIp(), "번"), "그 IP에서 그 아이디만 " + lock, PER_ACCOUNT_AND_IP_KEY),
                AppliedLimit.throttle(50, RateLimitArea.SIGN_IN.label(), counted, AppliedLimit.PER_ADDRESS,
                        AppliedLimit.most(window, now.perIp(), "번"), "그 IP의 로그인 " + lock, PER_IP_KEY),
                AppliedLimit.feature(112, "로그인", counted, "아이디마다",
                        AppliedLimit.most(window, now.perAccount(), "번"), "그 아이디의 로그인 " + lock, PER_ACCOUNT_KEY));
    }

    @Transactional(readOnly = true)
    public LoginLimits current() {
        return new LoginLimits(Duration.ofMinutes(value(WINDOW_KEY)), Duration.ofMinutes(value(LOCK_KEY)),
                value(PER_ACCOUNT_AND_IP_KEY), value(PER_IP_KEY), value(PER_ACCOUNT_KEY));
    }

    private int value(String key) {
        return values.get(key).get();
    }
}
