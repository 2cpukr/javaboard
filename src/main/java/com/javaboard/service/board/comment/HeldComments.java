package com.javaboard.service.board.comment;

import java.util.Collection;
import java.util.Map;

/** Comments that something closed as secret and keeps closed; their authors are told so on the comment. */
public interface HeldComments {

    /** Of these comments, those kept closed, each with where it stands ({@code CommentView.heldAd}). */
    Map<Long, String> notes(Collection<Long> commentIds);
}
