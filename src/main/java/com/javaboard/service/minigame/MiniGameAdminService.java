package com.javaboard.service.minigame;

import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SettingChanges;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.StoredSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The admin menu {@value #MENU} (미니 게임): one tab per {@link MiniGameSettings} bean with its settings, saved
 * together through {@link SettingChanges} (each value validated by its definition, audited as
 * {@code SITE_SETTING_UPDATE} by key). Only the game's own keys are accepted.
 */
@Service
public class MiniGameAdminService {

    public static final String MENU = "minigames";
    static final String NOT_FOUND = "미니 게임을 찾을 수 없습니다.";
    static final String UNKNOWN_KEY = "이 게임의 설정이 아닙니다.";

    /** One game's tab, its settings as the settings screen shows them ({@code SettingRows}). */
    public record Game(String key, String label, String page, String part, List<SiteSettingResponse> settings,
                       MiniGameSettings.Payback payback) {
    }

    private final List<MiniGameSettings> games;
    private final StoredSettings settings;
    private final SettingChanges changes;

    public MiniGameAdminService(List<MiniGameSettings> games, StoredSettings settings, SettingChanges changes) {
        this.games = games.stream().sorted(Comparator.comparingInt(MiniGameSettings::gameOrder)
                .thenComparing(MiniGameSettings::gameKey)).toList();
        this.settings = settings;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public List<Game> games() {
        // One query for every tab.
        var stored = settings.values(games.stream().flatMap(game -> game.siteSettings().stream())
                .map(SiteSettingDefinition::key).toList());
        return games.stream().map(game -> new Game(game.gameKey(), game.gameLabel(),
                game.gamePage(), game.adminPart(), game.siteSettings().stream().map(definition -> shown(game, definition,
                        stored.getOrDefault(definition.key(), definition.defaultValue()))).toList(),
                game.payback())).toList();
    }

    /** Saves the values of one game's settings that changed; a key of another game is refused. */
    @Transactional
    public void update(String gameKey, Map<String, String> values) {
        var game = game(gameKey);
        var definitions = game.siteSettings();
        for (var key : values.keySet()) {
            if (definitions.stream().noneMatch(definition -> definition.key().equals(key))) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, key, UNKNOWN_KEY);
            }
        }
        for (var definition : definitions) {
            var value = values.get(definition.key());
            var current = current(definition);
            if (value != null && !value.strip().equals(current)) {
                changes.saveIfChanged(definition.key(), current, game.stored(definition.key(), value.strip()));
            }
        }
    }

    /** Refuses a nickname that could not be saved as this setting of the game. */
    @Transactional(readOnly = true)
    public void requireNickname(String gameKey, String key, String nickname) {
        var game = game(gameKey);
        if (!game.nickname(key)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, key, UNKNOWN_KEY);
        }
        game.stored(key, nickname.strip());
    }

    private MiniGameSettings game(String gameKey) {
        return games.stream().filter(found -> found.gameKey().equals(gameKey)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    /** The first setting, the game's switch, also says what the game is. */
    private static SiteSettingResponse shown(MiniGameSettings game, SiteSettingDefinition definition, String value) {
        var says = definition.equals(game.siteSettings().getFirst()) && !game.gameDescription().isEmpty()
                ? definition.title() + ". " + game.gameDescription() : definition.description();
        return new SiteSettingResponse(definition.key(), value,
                game.nickname(definition.key()) ? SiteSettingRow.NICKNAME : definition.valueType(),
                says, null, null, 0, null, definition.choices());
    }

    private String current(SiteSettingDefinition definition) {
        return settings.value(definition.key()).orElse(definition.defaultValue());
    }
}
