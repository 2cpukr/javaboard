package com.javaboard.service.minigame;

/**
 * One mini game on the games page ({@code /games}). A new game is a bean implementing this, with its own page, icon and
 * settings; the games page and the sidebar's shortcuts pick it up. Games are off until the administrator turns them on.
 */
public interface MiniGame {

    /** Its key: the {@code minigame_plays.game} of its rounds (at most 30 characters), e.g. {@code snail}. */
    String key();

    /** Its name on the games page. */
    String name();

    /** One line about it on the games page. */
    String summary();

    /** Its page, e.g. {@code /games/snail}. */
    String path();

    /**
     * Its icon in the sidebar's shortcuts, which opens its page: a fragment expression such as {@code games/snail :: icon},
     * an outline like those beside it (fragments/quick-icons).
     */
    String icon();

    /** Whether the administrator turned it on. */
    boolean enabled();

    /** Whether the app has it too: a game with the app's own API and screen. Others are not named to the app. */
    default boolean inApp() {
        return true;
    }

    /** Its place on the games page and among the shortcuts (smaller first); below 0 it stands before the attendance check. */
    default int order() {
        return 0;
    }
}
