package com.javaboard.service.minigame;

/**
 * One mini game on the games page ({@code /games}). A new game is a bean implementing this, with its own page and
 * settings; the games page and the sidebar's icon pick it up. Games are off until the administrator turns them on.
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

    /** Whether the administrator turned it on. */
    boolean enabled();

    /** Its place on the games page (smaller first). */
    default int order() {
        return 0;
    }
}
