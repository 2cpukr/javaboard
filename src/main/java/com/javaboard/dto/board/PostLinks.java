package com.javaboard.dto.board;

/** Addresses of posts and comments on the site. */
public final class PostLinks {

    /** What follows a post's address, before the comment's id, to open it at that comment. */
    public static final String COMMENT = "?c=";

    private PostLinks() {
    }

    public static String post(String boardCode, Long articleId) {
        return "/boards/" + boardCode + "/" + articleId;
    }

    /**
     * A comment ({@code /boards/free/12?c=34}): the post with the comment page that holds it, which
     * {@code site-ui/board.js} then scrolls to the comment.
     */
    public static String comment(String boardCode, Long articleId, Long commentId) {
        return post(boardCode, articleId) + COMMENT + commentId;
    }
}
