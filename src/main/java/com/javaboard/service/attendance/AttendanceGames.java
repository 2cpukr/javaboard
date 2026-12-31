package com.javaboard.service.attendance;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Every {@link AttendanceGame} bean (the core's and a site's) and which one the site uses: the setting
 * {@value #MODE_KEY} (출석체크 방식), whose choices are the games found. The site starts with rock-paper-scissors, also
 * when the chosen game was removed; an attendance of a removed game is shown like a greeting.
 */
@Component
public class AttendanceGames implements SiteSettingDefinitions {

    public static final String MODE_KEY = "attendance.mode";
    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9_-]{0,39}");

    private final Map<String, AttendanceGame> games = new LinkedHashMap<>();
    private final AttendanceGame starting;
    private final AttendanceGame plain;
    private final CachedSetting<String> mode;

    public AttendanceGames(List<AttendanceGame> found, RpsGame rps, GreetingGame greeting, SettingCache cache) {
        found.stream().sorted(Comparator.comparingInt(AttendanceGame::order).thenComparing(AttendanceGame::key))
                .forEach(game -> {
                    if (!KEY.matcher(game.key()).matches()) {
                        throw new IllegalStateException("Attendance game key must be lower case letters, digits, - or _ "
                                + "(at most 40): " + game.key());
                    }
                    if (games.putIfAbsent(game.key(), game) != null) {
                        throw new IllegalStateException("Two attendance games with the key " + game.key());
                    }
                });
        this.starting = rps;
        this.plain = greeting;
        this.mode = cache.of(MODE_KEY, this::parse, rps.key());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ATTENDANCE;
    }

    @Override
    public String settingsPage() {
        return AttendanceAdminService.PAGE;
    }

    /** The attendance settings changed most come first (user decision 2026-12-25); the group's others follow in key order. */
    @Override
    public List<String> startingOrder() {
        return List.of(AttendanceSettings.ENABLED_KEY, MODE_KEY, AttendanceRpsSettings.PHRASES_KEY,
                AttendanceRpsSettings.MIN_LENGTH_KEY, AttendanceRpsSettings.MAX_LENGTH_KEY,
                AttendanceSettings.ARRIVAL_BONUSES_KEY, AttendanceRpsSettings.HOURS_KEY, AttendanceRpsSettings.IP_ONCE_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.choice(MODE_KEY, starting.key(), "출석체크 방식 (가위바위보나 글자수 맞히기, 방식마다 쓰는 설정이 다름)", games.values().stream()
                .map(game -> new SiteSettingDefinition.Choice(game.key(), game.label())).toList()));
    }

    /** The game the site uses now. */
    public AttendanceGame current() {
        return games.getOrDefault(mode.get(), starting);
    }

    /** The game an attendance was played with, or the greeting when that game is gone (e.g. a site removed it). */
    public AttendanceGame of(String key) {
        return key == null ? plain : games.getOrDefault(key, plain);
    }

    /** Every game, in listing order. */
    public List<AttendanceGame> all() {
        return List.copyOf(games.values());
    }

    private Optional<String> parse(String value) {
        var key = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return games.containsKey(key) ? Optional.of(key) : Optional.empty();
    }
}
