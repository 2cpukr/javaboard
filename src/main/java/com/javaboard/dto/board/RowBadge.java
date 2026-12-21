package com.javaboard.dto.board;

/**
 * A short mark a board skin puts after a post's title in the basic list ({@code rowBadges}, by post id, from
 * {@code BoardSkin.rowBadges}): e.g. a Q&A question's reward or "채택 완료".
 *
 * @param done drawn as finished (green) rather than open (amber)
 */
public record RowBadge(String text, boolean done) {
}
