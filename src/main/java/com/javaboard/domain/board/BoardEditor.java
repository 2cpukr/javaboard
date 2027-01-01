package com.javaboard.domain.board;

/**
 * How a board takes post text: plain text or through the web editor. Switching a board back to text leaves its editor
 * posts as they are until they are edited.
 */
public record BoardEditor(ContentFormat format) {

    public static final BoardEditor TEXT = new BoardEditor(ContentFormat.TEXT);

    public BoardEditor {
        format = format == null ? ContentFormat.TEXT : format;
    }

    /**
     * For site repositories whose tests still give a board its own size of a picture: it is the site's now
     * ({@code EditorImageLimit}), so {@code imageMaxKb} counts for nothing.
     */
    @Deprecated
    public BoardEditor(ContentFormat format, int imageMaxKb) {
        this(format);
    }

    public boolean isRich() {
        return format == ContentFormat.RICH;
    }
}
