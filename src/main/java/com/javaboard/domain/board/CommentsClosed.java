package com.javaboard.domain.board;

/**
 * Who closed a post's comments ({@code articles.comments_closed}, V179): nobody writes, answers or changes a comment on it
 * until they are opened again. What the author closed, the author or whoever moderates the post opens; what a moderator
 * closed, only a moderator.
 */
public enum CommentsClosed {
    AUTHOR("글쓴이가 댓글을 닫았습니다."),
    MANAGER("관리자가 댓글을 닫았습니다.");

    private final String notice;

    CommentsClosed(String notice) {
        this.notice = notice;
    }

    /** What stands in place of the comment box. */
    public String notice() {
        return notice;
    }

    /**
     * Whether this viewer may close the post's comments or open them again: a moderator, and the author where the board
     * lets authors (and to open what they closed, once it no longer does). Not on a 1:1 문의 board (own posts only),
     * whose answers are comments.
     */
    public static boolean changeable(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        return viewerId != null && board.getListScope() == ListScope.ALL
                && (moderator || (article.isWrittenBy(viewerId) && (article.getCommentsClosed() == null
                        ? board.letsAuthorsCloseComments() : article.getCommentsClosed() == AUTHOR)));
    }
}
