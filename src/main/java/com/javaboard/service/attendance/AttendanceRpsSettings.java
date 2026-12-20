package com.javaboard.service.attendance;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.attendance.RpsResult;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Which attendance the site uses and the rock-paper-scissors attendance's settings (group 출석체크, edited on the site
 * settings screen): the kind ({@value #MODE_KEY}: greeting or rps), the points range of each result, the bonuses of N
 * days in a row with the same result, the suggested phrases (at most {@value #MAX_PHRASES}), the phrase's length, one
 * attendance per address a day and the hours members may attend. The last two apply to both kinds.
 */
@Component
public class AttendanceRpsSettings implements SiteSettingDefinitions {

    public static final String MODE_KEY = "attendance.mode";
    public static final String GREETING = "greeting";
    public static final String RPS = "rps";
    public static final String WIN_POINTS_KEY = "attendance.rps.win_points";
    public static final String DRAW_POINTS_KEY = "attendance.rps.draw_points";
    public static final String LOSE_POINTS_KEY = "attendance.rps.lose_points";
    public static final String WIN_BONUS_KEY = "attendance.rps.win_bonus";
    public static final String DRAW_BONUS_KEY = "attendance.rps.draw_bonus";
    public static final String LOSE_BONUS_KEY = "attendance.rps.lose_bonus";
    public static final String PHRASES_KEY = "attendance.rps.phrases";
    public static final String MIN_LENGTH_KEY = "attendance.rps.min_length";
    public static final String MAX_LENGTH_KEY = "attendance.rps.max_length";
    public static final String IP_ONCE_KEY = "attendance.ip_once";
    public static final String HOURS_KEY = "attendance.hours";

    public static final int MAX_PHRASES = 10;
    static final String DEFAULT_POINTS = "1-2";
    static final String DEFAULT_BONUS = "10:10, 15:15, 20:20";
    private static final Pattern RANGE = Pattern.compile("\\s*(\\d{1,6})\\s*(?:[-~]\\s*(\\d{1,6})\\s*)?");
    private static final Pattern BONUS = Pattern.compile("\\s*(\\d{1,3})\\s*:\\s*(\\d{1,6})\\s*");
    private static final Pattern HOURS = Pattern.compile("\\s*(\\d{1,2}:\\d{2})\\s*-\\s*(\\d{1,2}:\\d{2})\\s*");

    /** Points from {@code min} to {@code max}. */
    public record Range(int min, int max) {
        public String text() {
            return min == max ? min + "점" : min + "~" + max + "점";
        }
    }

    /** The hours members may attend, {@code from} up to and including {@code to} (service time zone). */
    public record Hours(LocalTime from, LocalTime to) {
        public boolean contains(LocalTime time) {
            var minute = time.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
            return !minute.isBefore(from) && !minute.isAfter(to);
        }

        public String text() {
            return from + " ~ " + to;
        }
    }

    private final CachedSetting<String> mode;
    private final Map<RpsResult, CachedSetting<Range>> points = new EnumMap<>(RpsResult.class);
    private final Map<RpsResult, CachedSetting<Map<Integer, Integer>>> bonuses = new EnumMap<>(RpsResult.class);
    private final CachedSetting<List<String>> phrases;
    private final CachedSetting<Integer> minLength;
    private final CachedSetting<Integer> maxLength;
    private final CachedSetting<Boolean> ipOnce;
    private final CachedSetting<Optional<Hours>> hours;
    private final Map<String, CachedSetting<?>> byKey = new HashMap<>();

    public AttendanceRpsSettings(SiteSettingRepository repository,
                                 @Value("${javaboard.attendance.cache-ttl:30s}") Duration ttl) {
        this.mode = keep(new CachedSetting<>(repository, MODE_KEY, AttendanceRpsSettings::parseMode, GREETING, ttl));
        for (var result : RpsResult.values()) {
            points.put(result, keep(new CachedSetting<>(repository, pointsKey(result), AttendanceRpsSettings::parseRange,
                    parseRange(DEFAULT_POINTS).orElseThrow(), ttl)));
            bonuses.put(result, keep(new CachedSetting<>(repository, bonusKey(result), AttendanceRpsSettings::parseBonus,
                    parseBonus(DEFAULT_BONUS).orElseThrow(), ttl)));
        }
        this.phrases = keep(new CachedSetting<>(repository, PHRASES_KEY, value -> Optional.of(lines(value)), List.of(), ttl));
        this.minLength = keep(new CachedSetting<>(repository, MIN_LENGTH_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 1, AttendanceSettings.MAX_GREETING_LENGTH, 10)), 10, ttl));
        this.maxLength = keep(new CachedSetting<>(repository, MAX_LENGTH_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 1, AttendanceSettings.MAX_GREETING_LENGTH, 100)), 100, ttl));
        this.ipOnce = keep(new CachedSetting<>(repository, IP_ONCE_KEY, value -> Optional.of(Boolean.parseBoolean(value)), false, ttl));
        this.hours = keep(new CachedSetting<>(repository, HOURS_KEY, value -> parseHours(value).map(Optional::of)
                .or(() -> Optional.of(Optional.empty())), Optional.empty(), ttl));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.FUN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var definitions = new ArrayList<SiteSettingDefinition>();
        definitions.add(SiteSettingDefinition.choice(MODE_KEY, GREETING, "출석체크 방식", List.of(
                new SiteSettingDefinition.Choice(GREETING, "덕담 글자수 맞히기"),
                new SiteSettingDefinition.Choice(RPS, "가위바위보"))));
        for (var result : RpsResult.values()) {
            definitions.add(new SiteSettingDefinition(pointsKey(result), "STRING", DEFAULT_POINTS,
                    "가위바위보 " + result.label() + " 포인트 (예: 1-2, 최소-최대)",
                    value -> parseRange(value).map(range -> range.min() + "-" + range.max()),
                    "\"최소-최대\"(예: 1-2) 또는 숫자 하나를 쓰세요."));
        }
        for (var result : RpsResult.values()) {
            definitions.add(new SiteSettingDefinition(bonusKey(result), "STRING", DEFAULT_BONUS,
                    "가위바위보 " + result.streakLabel() + " 부가 포인트 (\"연속 일수:포인트\"를 쉼표로, 예: 10:10, 15:15, 20:20, 비우면 없음)",
                    value -> parseBonus(value).map(AttendanceRpsSettings::joinBonus),
                    "\"연속 일수:포인트\"를 쉼표로 쓰세요(예: 10:10, 15:15)."));
        }
        definitions.add(new SiteSettingDefinition(PHRASES_KEY, "STRING", "",
                "가위바위보 출석 한마디 보기 (한 줄에 하나, " + MAX_PHRASES + "개까지, 회원은 고르거나 직접 씀)",
                value -> lines(value).size() <= MAX_PHRASES ? Optional.of(String.join("\n", lines(value))) : Optional.empty(),
                "한마디 보기는 " + MAX_PHRASES + "개까지 쓸 수 있습니다."));
        definitions.add(SiteSettingDefinition.number(MIN_LENGTH_KEY, 10, 1, AttendanceSettings.MAX_GREETING_LENGTH,
                "가위바위보 출석 한마디 최소 글자수", AttendanceSettings.INVALID_GREETING_LENGTH));
        definitions.add(SiteSettingDefinition.number(MAX_LENGTH_KEY, 100, 1, AttendanceSettings.MAX_GREETING_LENGTH,
                "가위바위보 출석 한마디 최대 글자수", AttendanceSettings.INVALID_GREETING_LENGTH));
        definitions.add(SiteSettingDefinition.bool(IP_ONCE_KEY, false,
                "한 IP에서 하루 한 번만 출석 (IP는 저장하지 않고 그날의 해시만 두었다가 다음 날 지움)"));
        definitions.add(new SiteSettingDefinition(HOURS_KEY, "STRING", "",
                "출석할 수 있는 시간 (예: 00:00-23:59, 서비스 시간대, 비우면 하루 종일)",
                value -> value == null || value.isBlank() ? Optional.of("")
                        : parseHours(value).map(found -> found.from() + "-" + found.to()),
                "\"시:분-시:분\"(예: 06:00-23:59)으로 쓰세요."));
        return definitions;
    }

    public boolean rps() {
        return RPS.equals(mode.get());
    }

    public Range points(RpsResult result) {
        return points.get(result).get();
    }

    /** The bonus of {@code days} in a row with {@code result} (0 unless the administrator set that day count). */
    public int bonus(RpsResult result, int days) {
        return bonuses.get(result).get().getOrDefault(days, 0);
    }

    public Map<Integer, Integer> bonuses(RpsResult result) {
        return bonuses.get(result).get();
    }

    public List<String> phrases() {
        return phrases.get();
    }

    public int minLength() {
        return Math.min(minLength.get(), maxLength.get());
    }

    public int maxLength() {
        return maxLength.get();
    }

    public boolean ipOnce() {
        return ipOnce.get();
    }

    public Optional<Hours> hours() {
        return hours.get();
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

    static String pointsKey(RpsResult result) {
        return switch (result) {
            case WIN -> WIN_POINTS_KEY;
            case DRAW -> DRAW_POINTS_KEY;
            case LOSE -> LOSE_POINTS_KEY;
        };
    }

    static String bonusKey(RpsResult result) {
        return switch (result) {
            case WIN -> WIN_BONUS_KEY;
            case DRAW -> DRAW_BONUS_KEY;
            case LOSE -> LOSE_BONUS_KEY;
        };
    }

    static Optional<String> parseMode(String value) {
        var mode = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return GREETING.equals(mode) || RPS.equals(mode) ? Optional.of(mode) : Optional.empty();
    }

    static Optional<Range> parseRange(String value) {
        var matcher = RANGE.matcher(value == null ? "" : value);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        int min = Integer.parseInt(matcher.group(1));
        int max = matcher.group(2) == null ? min : Integer.parseInt(matcher.group(2));
        return min <= max && max <= AttendanceSettings.MAX_POINTS ? Optional.of(new Range(min, max)) : Optional.empty();
    }

    static Optional<Map<Integer, Integer>> parseBonus(String value) {
        var result = new LinkedHashMap<Integer, Integer>();
        if (value == null || value.isBlank()) {
            return Optional.of(result);
        }
        for (var part : value.split(",")) {
            var matcher = BONUS.matcher(part);
            if (!matcher.matches()) {
                return Optional.empty();
            }
            int days = Integer.parseInt(matcher.group(1));
            int bonus = Integer.parseInt(matcher.group(2));
            if (days < 1 || bonus > AttendanceSettings.MAX_POINTS) {
                return Optional.empty();
            }
            result.put(days, bonus);
        }
        return Optional.of(result);
    }

    static String joinBonus(Map<Integer, Integer> bonus) {
        return bonus.entrySet().stream().map(entry -> entry.getKey() + ":" + entry.getValue()).collect(Collectors.joining(", "));
    }

    static Optional<Hours> parseHours(String value) {
        var matcher = HOURS.matcher(value == null ? "" : value);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            var from = LocalTime.parse(pad(matcher.group(1)));
            var to = LocalTime.parse(pad(matcher.group(2)));
            return from.isAfter(to) ? Optional.empty() : Optional.of(new Hours(from, to));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static String pad(String time) {
        return time.length() == 4 ? "0" + time : time;
    }

    private static List<String> lines(String value) {
        return value == null ? List.of() : value.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }
}
