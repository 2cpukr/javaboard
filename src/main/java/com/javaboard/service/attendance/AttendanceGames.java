package com.javaboard.service.attendance;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Every {@link AttendanceGame} bean (the core's and a site's) and which one the site uses: the setting
 * {@value #MODE_KEY} (출석체크 방식), whose choices are the games found. An unknown or removed game falls back to the
 * greeting.
 */
@Component
public class AttendanceGames implements SiteSettingDefinitions {

    public static final String MODE_KEY = "attendance.mode";
    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9_-]{0,39}");

    private final Map<String, AttendanceGame> games = new LinkedHashMap<>();
    private final AttendanceGame fallback;
    private final CachedSetting<String> mode;

    public AttendanceGames(List<AttendanceGame> found, GreetingGame greeting, SiteSettingRepository repository,
                           @Value("${javaboard.attendance.cache-ttl:30s}") Duration ttl) {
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
        this.fallback = greeting;
        this.mode = new CachedSetting<>(repository, MODE_KEY, this::parse, greeting.key(), ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.FUN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.choice(MODE_KEY, fallback.key(), "출석체크 방식", games.values().stream()
                .map(game -> new SiteSettingDefinition.Choice(game.key(), game.label())).toList()));
    }

    /** The game the site uses now. */
    public AttendanceGame current() {
        return games.getOrDefault(mode.get(), fallback);
    }

    /** The game an attendance was played with, or the greeting when that game is gone (e.g. a site removed it). */
    public AttendanceGame of(String key) {
        return key == null ? fallback : games.getOrDefault(key, fallback);
    }

    /** Every game, in listing order. */
    public List<AttendanceGame> all() {
        return List.copyOf(games.values());
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (MODE_KEY.equals(event.key())) {
            mode.evict();
        }
    }

    private Optional<String> parse(String value) {
        var key = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return games.containsKey(key) ? Optional.of(key) : Optional.empty();
    }
}
