package com.javaboard.service.board;

/**
 * Refuses (403) a post its skin made secret because it is over ({@code BoardSkin.endedNotice}, e.g. a closed trade);
 * the message is the notice, and the page leads back to the board's list. Pressed in a list, it
 * is told there like any secret post ({@code SecretPostController}).
 */
public class EndedPostException extends SecretPostException {

    public EndedPostException(String notice) {
        super(notice);
    }
}
