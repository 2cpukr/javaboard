package com.javaboard.dto.collection;

/**
 * One post on a collection's page.
 *
 * @param path     where it opens; for a visitor who has to sign in first, the sign-in that leads there
 * @param opening  the start of its text; {@code null} when the viewer may not see it
 * @param imageUrl its picture, {@code null} for none (or like {@code opening})
 * @param date     when it was written, {@code null} for a visitor who sees its title alone
 * @param scope    who can read it, for the collection's own member only
 * @param authorId who wrote it (for the server only)
 */
public record CollectionTile(Long articleId, String path, String title, String board, String boardCode, String date, String opening,
                             String imageUrl, CollectionScope scope, Long authorId) {

    private static final String SIGN_IN = "/login?next=";

    /** The title alone, for a visitor who has to sign in to open it. */
    public static CollectionTile signIn(Long articleId, String path, String title, String board, String boardCode, Long authorId) {
        return new CollectionTile(articleId, SIGN_IN + path, title, board, boardCode, null, null, null, null, authorId);
    }

    public boolean signsIn() {
        return path.startsWith(SIGN_IN);
    }

    /** The link's {@code rel}: search engines need not follow one that leads to the sign-in. */
    public String rel() {
        return signsIn() ? "nofollow" : null;
    }
}
