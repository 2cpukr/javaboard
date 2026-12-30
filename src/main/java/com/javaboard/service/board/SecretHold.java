package com.javaboard.service.board;

/** Something that closed a post as secret and keeps its author from opening it again; a moderator still may ({@link OwnPosts}). */
public interface SecretHold {

    boolean holds(Long articleId);
}
