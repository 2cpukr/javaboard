package com.javaboard.service.board.comment;

import java.util.Collection;
import java.util.Map;

/**
 * Comments the site's AI reported as advertisements that nobody said nothing is wrong with: their authors can neither
 * edit nor delete them, and are told so on the comment.
 */
public interface HeldComments {

    /** @param note of one the AI closed as secret, where it stands ({@code CommentView.heldAd}); {@code null} for an open one */
    record Report(String note) {
    }

    /** Of these comments, those that are so. */
    Map<Long, Report> of(Collection<Long> commentIds);
}
