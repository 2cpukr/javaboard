package com.javaboard.service.app;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.GuessLimiter;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * How often a member changing the username may name one that is taken ({@link UsernameChange}): each such answer tells
 * that an account with that username exists. {@value #MOST_KEY} (10) within {@value #WINDOW_KEY} (10 minutes), or
 * {@value #DAILY_KEY} (20) within a day, stop that member's username changes for {@value #LOCK_KEY} (24 hours; user
 * decision 2026-12-23). Counted per member, in memory per server ({@link GuessLimiter}). Only super administrators see
 * and change the numbers (group {@link SettingGroups#LOGIN}).
 */
@Component
public class UsernameTries implements SiteSettingDefinitions, AppliedLimits {

    public static final String WINDOW_KEY = "login.username_taken_minutes";
    public static final String MOST_KEY = "login.username_taken_max";
    public static final String DAILY_KEY = "login.username_taken_daily_max";
    public static final String LOCK_KEY = "login.username_taken_lock_hours";
    static final NumberSetting WINDOW = new NumberSetting(WINDOW_KEY, 10, 1, 1440);
    static final NumberSetting MOST = new NumberSetting(MOST_KEY, 10, 1, 1000);
    static final NumberSetting DAILY = new NumberSetting(DAILY_KEY, 20, 1, 1000);
    static final NumberSetting LOCK = new NumberSetting(LOCK_KEY, 24, 1, 24);
    private static final Duration DAY = Duration.ofDays(1);

    private final CachedSetting<Integer> window;
    private final CachedSetting<Integer> most;
    private final CachedSetting<Integer> daily;
    private final CachedSetting<Integer> lock;
    private final GuessLimiter quick;
    private final GuessLimiter day;
    private final DisplayTime displayTime;

    public UsernameTries(SettingCache settings, DisplayTime displayTime) {
        this.displayTime = displayTime;
        this.window = settings.number(WINDOW);
        this.most = settings.number(MOST);
        this.daily = settings.number(DAILY);
        this.lock = settings.number(LOCK);
        this.quick = new GuessLimiter(most::get, () -> Duration.ofMinutes(window.get()), this::lockTime);
        this.day = new GuessLimiter(daily::get, () -> DAY, this::lockTime);
    }

    private Duration lockTime() {
        return Duration.ofHours(lock.get());
    }

    /** Refuses (429 on {@code username}) while the member's username changes are stopped. */
    void requireAllowed(Long userId) {
        Stream.of(quick, day).map(tries -> tries.lockRemaining(key(userId))).flatMap(Optional::stream)
                .max(Duration::compareTo).ifPresent(left -> {
                    throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "username",
                            "이미 사용 중인 아이디를 여러 번 넣어 지금은 아이디를 바꿀 수 없습니다. "
                                    + displayTime.formatMinutes(Instant.now().plus(left).plusSeconds(59)) + "부터 다시 바꿀 수 있습니다.");
                });
    }

    /** Counts a username the member named that is taken. */
    void recordTaken(Long userId) {
        quick.recordFailure(key(userId));
        day.recordFailure(key(userId));
    }

    private static String key(Long userId) {
        return "username:" + userId;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                WINDOW.definition("아이디 바꾸기에서 \"이미 사용 중\"이 나온 횟수를 세는 시간(분, 1~1440)",
                        "아이디 바꾸기 횟수를 세는 시간은 1~1440분 사이의 정수로 입력하세요."),
                MOST.definition("횟수를 세는 시간(login.username_taken_minutes) 안에 \"이미 사용 중\"이 몇 번 나오면 그 회원의 아이디 바꾸기를 막을지(1~1000회): "
                        + "남의 아이디가 있는지 알아보지 못하게 함", "아이디 바꾸기 횟수는 1~1000 사이의 정수로 입력하세요."),
                DAILY.definition("하루에 \"이미 사용 중\"이 몇 번 나오면 그 회원의 아이디 바꾸기를 막을지(1~1000회)",
                        "아이디 바꾸기 하루 횟수는 1~1000 사이의 정수로 입력하세요."),
                LOCK.definition("아이디 바꾸기를 막는 시간(시간, 1~24). 하루 안에 다시 막히면 두 배씩 늘어 최대 24시간",
                        "아이디 바꾸기를 막는 시간은 1~24시간 사이의 정수로 입력하세요."));
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.feature(113, "아이디 바꾸기", "\"이미 사용 중\"이 나온 횟수", AppliedLimit.PER_MEMBER,
                Stream.concat(AppliedLimit.most(window.get() + "분", most.get(), "번").stream(),
                        AppliedLimit.most("하루", daily.get(), "번").stream()).toList(),
                "아이디 바꾸기만 " + lock.get() + "시간 차단", MOST_KEY));
    }
}
