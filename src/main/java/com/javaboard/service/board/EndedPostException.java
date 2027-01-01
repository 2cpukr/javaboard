package com.javaboard.service.board;

/**
 * Refuses (403) a post its skin made secret because it is over ({@code BoardSkin.endedNotice}, e.g. a closed trade) or
 * a manager confirmed as an advertisement; the message is the notice, and the page leads back to the board's list. Pressed in a list, it
 * is told there like any secret post ({@code SecretPostController}).
 */
public class EndedPostException extends SecretPostException {

    private final boolean forSomeMembers;

    /** @param forSomeMembers members besides its author may still open it: a visitor is offered to sign in */
    EndedPostException(String notice, boolean forSomeMembers) {
        super(notice);
        this.forSomeMembers = forSomeMembers;
    }

    public boolean isForSomeMembers() {
        return forSomeMembers;
    }
}
