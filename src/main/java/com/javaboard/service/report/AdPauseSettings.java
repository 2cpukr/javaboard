package com.javaboard.service.report;

import com.javaboard.dto.adcheck.AdPauseView;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * How long a member whose post or comment the AI closed as an advertisement may not write ({@link AdPauses}): the first
 * time, the second, and from the third on (1, 24 and 48 hours, user decision 2027-01-01), and for how many days a time
 * counts. Changed on the admin screen AI 광고 글 찾기.
 */
@Component
public class AdPauseSettings implements SiteSettingDefinitions {

    public static final String ON_KEY = "ad_check.pause";
    public static final String FIRST_KEY = "ad_check.pause_first_hours";
    public static final String SECOND_KEY = "ad_check.pause_second_hours";
    public static final String THIRD_KEY = "ad_check.pause_third_hours";
    public static final String DAYS_KEY = "ad_check.pause_days";
    static final int MAX_HOURS = 720;
    private static final String HOURS = "글쓰기 정지 시간은 0~" + MAX_HOURS + " 사이의 정수로 입력하세요.";
    private static final SiteSettingDefinition ON = SiteSettingDefinition.bool(ON_KEY, true,
            "AI가 광고로 보고 비밀글로 바꾼 글이나 댓글을 쓴 회원의 글과 댓글 쓰기를 한동안 멈춤 (true/false, 기본 true. 로그인과 읽기는 그대로)");
    private static final NumberSetting FIRST = new NumberSetting(FIRST_KEY, 1, 0, MAX_HOURS);
    private static final NumberSetting SECOND = new NumberSetting(SECOND_KEY, 24, 0, MAX_HOURS);
    private static final NumberSetting THIRD = new NumberSetting(THIRD_KEY, 48, 0, MAX_HOURS);
    private static final NumberSetting DAYS = new NumberSetting(DAYS_KEY, 30, 1, 365);

    private final CachedSetting<Boolean> on;
    private final CachedSetting<Integer> first;
    private final CachedSetting<Integer> second;
    private final CachedSetting<Integer> third;
    private final CachedSetting<Integer> days;

    AdPauseSettings(SettingCache settings) {
        on = settings.flag(ON);
        first = settings.number(FIRST);
        second = settings.number(SECOND);
        third = settings.number(THIRD);
        days = settings.number(DAYS);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return "/admin/ad-check";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ON, FIRST.definition("AI 광고로 처음 걸렸을 때 글쓰기를 멈출 시간 (0~720, 기본 1, 0은 멈추지 않음)", HOURS),
                SECOND.definition("AI 광고로 두 번째 걸렸을 때 글쓰기를 멈출 시간 (0~720, 기본 24, 0은 멈추지 않음)", HOURS),
                THIRD.definition("AI 광고로 세 번째부터 걸릴 때마다 글쓰기를 멈출 시간 (0~720, 기본 48, 0은 멈추지 않음)", HOURS),
                DAYS.definition("AI 광고로 걸린 횟수를 세는 기간(일) (1~365, 기본 30)", "횟수를 세는 기간은 1~365 사이의 정수로 입력하세요."));
    }

    public AdPauseView view() {
        return new AdPauseView(on.get(), first.get(), second.get(), third.get(), days.get());
    }

    /** How long the {@code time}-th time stops writing (from 1); nothing while it is turned off. */
    Duration pauseOf(int time) {
        return !on.get() ? Duration.ZERO : Duration.ofHours(time <= 1 ? first.get() : time == 2 ? second.get() : third.get());
    }

    Duration counted() {
        return Duration.ofDays(days.get());
    }
}
