package com.javaboard.service.board.skin;

/** A built-in look administrators choose per board (list skins, latest-post skins). Skins are code, never uploaded. */
public interface Skin {

    /** Stored on the board: lower case letters, digits and underscores. */
    String id();

    /** The name administrators choose it by. */
    String label();

    /** What it is for, in a few words, shown under the names when it is chosen; empty for none. */
    default String description() {
        return "";
    }
}
