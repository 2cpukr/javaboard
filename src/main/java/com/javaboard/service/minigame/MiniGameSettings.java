package com.javaboard.service.minigame;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinitions;

import java.util.List;

/**
 * The settings of one mini game (or a game-like feature such as the comment bot). Every bean of this type gets a card
 * on the admin menu 미니 게임 ({@code /admin/minigames}) where its settings are changed together; the site settings
 * screen links there. A new game needs only this bean.
 */
public interface MiniGameSettings extends SiteSettingDefinitions {

    /** Its id in the admin screen's address (letters, digits and {@code -}), e.g. {@code snail}. */
    String gameKey();

    /** Its name on the admin screen. */
    String gameLabel();

    /** One sentence for the admin screen, or empty. */
    default String gameDescription() {
        return "";
    }

    /** The members' page of the game, or {@code null}. */
    default String gamePage() {
        return null;
    }

    /** Its place on the admin screen, smallest first. */
    default int gameOrder() {
        return 0;
    }

    /**
     * What a betting game pays back on average, worked out on the admin screen while the numbers are typed: the setting
     * holding how many equally likely results a round has, and the settings holding what the paying ones give (times the
     * bet). {@code null} for a game without bets.
     */
    record Payback(String resultsKey, List<String> timesKeys) {
    }

    default Payback payback() {
        return null;
    }

    /** How the admin screen shows the stored value (e.g. a member by nickname); as it is stored by default. */
    default String shown(String key, String stored) {
        return stored;
    }

    /** What is stored for the value typed on the admin screen, the other way round of {@link #shown}; may refuse it. */
    default String stored(String key, String typed) {
        return typed;
    }

    /** Whether the setting is a member typed by nickname: checked with {@link #stored} while it is typed. */
    default boolean nickname(String key) {
        return false;
    }

    @Override
    default String settingGroup() {
        return SettingGroups.MINI_GAME;
    }

    @Override
    default String settingsPage() {
        return "/admin/minigames";
    }
}
