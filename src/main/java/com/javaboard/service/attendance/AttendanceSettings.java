package com.javaboard.service.attendance;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The attendance settings (group 출석체크), edited on the attendance admin screen: on/off, the range of the random
 * points, the greeting's length (the drawn length is 1 to it), the multiplier for a matched length, the arrival bonus
 * of each of the first members of the day, the bonus of every N days in a row and the greetings per page.
 */
@Component
public class AttendanceSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "attendance.enabled";
    public static final String MIN_POINTS_KEY = "attendance.min_points";
    public static final String MAX_POINTS_KEY = "attendance.max_points";
    public static final String GREETING_LENGTH_KEY = "attendance.greeting_length";
    public static final String MULTIPLIER_KEY = "attendance.multiplier";
    public static final String ARRIVAL_BONUSES_KEY = "attendance.arrival_bonuses";
    public static final String STREAK_DAYS_KEY = "attendance.streak_days";
    public static final String STREAK_BONUS_KEY = "attendance.streak_bonus";
    public static final String PAGE_SIZE_KEY = "attendance.page_size";

    public static final int MAX_POINTS = 100_000;
    public static final int MAX_GREETING_LENGTH = 200;
    public static final int MAX_MULTIPLIER = 100;
    public static final int MAX_ARRIVALS = 100;
    public static final int MAX_STREAK_DAYS = 365;
    public static final int MAX_PAGE_SIZE = 100;
    static final String DEFAULT_ARRIVAL_BONUSES = "100,50,30,10,10,10,10,10,10,10";

    public static final String INVALID_POINTS = "포인트는 0~" + MAX_POINTS + " 사이의 정수여야 합니다.";
    public static final String INVALID_RANGE = "최소 포인트가 최대 포인트보다 클 수 없습니다.";
    public static final String INVALID_GREETING_LENGTH = "덕담 글자수는 1~" + MAX_GREETING_LENGTH + "자여야 합니다.";
    public static final String INVALID_MULTIPLIER = "배수는 1~" + MAX_MULTIPLIER + " 사이의 정수여야 합니다.";
    public static final String INVALID_ARRIVAL_BONUSES = "선착순 보너스는 1등부터 쉼표로, 0~" + MAX_POINTS + "점을 "
            + MAX_ARRIVALS + "명까지 입력하세요.";
    public static final String INVALID_STREAK_DAYS = "연속 출석 일수는 0~" + MAX_STREAK_DAYS + "일이어야 합니다(0은 보너스 없음).";
    public static final String INVALID_PAGE_SIZE = "목록 수는 1~" + MAX_PAGE_SIZE + " 사이의 정수여야 합니다.";

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> minPoints;
    private final CachedSetting<Integer> maxPoints;
    private final CachedSetting<Integer> greetingLength;
    private final CachedSetting<Integer> multiplier;
    private final CachedSetting<List<Integer>> arrivalBonuses;
    private final CachedSetting<Integer> streakDays;
    private final CachedSetting<Integer> streakBonus;
    private final CachedSetting<Integer> pageSize;
    private final Map<String, CachedSetting<?>> byKey = new HashMap<>();

    public AttendanceSettings(SiteSettingRepository repository,
                              @Value("${javaboard.attendance.cache-ttl:30s}") Duration ttl) {
        this.enabled = keep(new CachedSetting<>(repository, ENABLED_KEY, value -> Optional.of(Boolean.parseBoolean(value)), true, ttl));
        this.minPoints = keep(number(repository, MIN_POINTS_KEY, 0, MAX_POINTS, 1, ttl));
        this.maxPoints = keep(number(repository, MAX_POINTS_KEY, 0, MAX_POINTS, 10, ttl));
        this.greetingLength = keep(number(repository, GREETING_LENGTH_KEY, 1, MAX_GREETING_LENGTH, 20, ttl));
        this.multiplier = keep(number(repository, MULTIPLIER_KEY, 1, MAX_MULTIPLIER, 5, ttl));
        this.arrivalBonuses = keep(new CachedSetting<>(repository, ARRIVAL_BONUSES_KEY, AttendanceSettings::parseBonuses,
                parseBonuses(DEFAULT_ARRIVAL_BONUSES).orElseThrow(), ttl));
        this.streakDays = keep(number(repository, STREAK_DAYS_KEY, 0, MAX_STREAK_DAYS, 7, ttl));
        this.streakBonus = keep(number(repository, STREAK_BONUS_KEY, 0, MAX_POINTS, 50, ttl));
        this.pageSize = keep(number(repository, PAGE_SIZE_KEY, 1, MAX_PAGE_SIZE, 20, ttl));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.FUN;
    }

    @Override
    public String settingsPage() {
        return "/admin/attendance";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.bool(ENABLED_KEY, true, "출석체크 사용 (관리자 > 출석체크 화면에서 수정)"),
                SiteSettingDefinition.number(MIN_POINTS_KEY, 1, 0, MAX_POINTS, "출석 랜덤 포인트 최소", INVALID_POINTS),
                SiteSettingDefinition.number(MAX_POINTS_KEY, 10, 0, MAX_POINTS, "출석 랜덤 포인트 최대", INVALID_POINTS),
                SiteSettingDefinition.number(GREETING_LENGTH_KEY, 20, 1, MAX_GREETING_LENGTH,
                        "덕담 최대 글자수 (예상 글자수는 1~이 값에서 뽑음)", INVALID_GREETING_LENGTH),
                SiteSettingDefinition.number(MULTIPLIER_KEY, 5, 1, MAX_MULTIPLIER,
                        "덕담 글자수가 예상 글자수와 같을 때 랜덤 포인트에 곱하는 배수", INVALID_MULTIPLIER),
                new SiteSettingDefinition(ARRIVAL_BONUSES_KEY, "STRING", DEFAULT_ARRIVAL_BONUSES,
                        "선착순 보너스 (1등부터 쉼표로, 개수가 인원)",
                        value -> parseBonuses(value).map(AttendanceSettings::joinBonuses), INVALID_ARRIVAL_BONUSES),
                SiteSettingDefinition.number(STREAK_DAYS_KEY, 7, 0, MAX_STREAK_DAYS,
                        "연속 출석 보너스를 주는 일수 (이 일수마다, 0은 없음)", INVALID_STREAK_DAYS),
                SiteSettingDefinition.number(STREAK_BONUS_KEY, 50, 0, MAX_POINTS, "연속 출석 보너스 포인트", INVALID_POINTS),
                SiteSettingDefinition.number(PAGE_SIZE_KEY, 20, 1, MAX_PAGE_SIZE, "덕담 목록 수", INVALID_PAGE_SIZE));
    }

    public boolean enabled() {
        return enabled.get();
    }

    public int minPoints() {
        return Math.min(minPoints.get(), maxPoints.get());
    }

    public int maxPoints() {
        return Math.max(minPoints.get(), maxPoints.get());
    }

    public int greetingLength() {
        return greetingLength.get();
    }

    public int multiplier() {
        return multiplier.get();
    }

    /** The bonus of each arrival rank, first one first; its size is how many members get one. */
    public List<Integer> arrivalBonuses() {
        return arrivalBonuses.get();
    }

    /** The bonus of an arrival rank (1 = first of the day); 0 past the list. */
    public int arrivalBonus(int rank) {
        var bonuses = arrivalBonuses.get();
        return rank >= 1 && rank <= bonuses.size() ? bonuses.get(rank - 1) : 0;
    }

    public int streakDays() {
        return streakDays.get();
    }

    public int streakBonus() {
        return streakBonus.get();
    }

    /** The streak bonus of the n-th day in a row: on every {@link #streakDays()}-th day, 0 otherwise. */
    public int streakBonus(int daysInRow) {
        int every = streakDays.get();
        return every > 0 && daysInRow > 0 && daysInRow % every == 0 ? streakBonus.get() : 0;
    }

    public int pageSize() {
        return pageSize.get();
    }

    /** Comma-separated whole numbers 0..{@value #MAX_POINTS}, at most {@value #MAX_ARRIVALS}; empty = no bonus. */
    public static Optional<List<Integer>> parseBonuses(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of(List.of());
        }
        var parts = value.split(",", -1);
        if (parts.length > MAX_ARRIVALS) {
            return Optional.empty();
        }
        var bonuses = new ArrayList<Integer>();
        for (var part : parts) {
            var number = SiteSettingDefinition.wholeNumber(part.strip(), 0, MAX_POINTS);
            if (number.isEmpty()) {
                return Optional.empty();
            }
            bonuses.add(Integer.parseInt(number.get()));
        }
        return Optional.of(List.copyOf(bonuses));
    }

    public static String joinBonuses(List<Integer> bonuses) {
        return bonuses.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        var setting = byKey.get(event.key());
        if (setting != null) {
            setting.evict();
        }
    }

    private <T> CachedSetting<T> keep(CachedSetting<T> setting) {
        byKey.put(setting.key(), setting);
        return setting;
    }

    private static CachedSetting<Integer> number(SiteSettingRepository repository, String key, int min, int max,
                                                 int defaultValue, Duration ttl) {
        return new CachedSetting<>(repository, key,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, min, max, defaultValue)), defaultValue, ttl);
    }
}
