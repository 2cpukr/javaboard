package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Who sees a secret post or comment: its own author, top administrators, the board's managers and who handles the
 * post ({@code moderator}, {@code BoardPermissions.moderate}: {@link PostHandler}).
 * A secret comment also by the post's author and whoever it answers, where its board shares them (게시판 설정 "비밀 댓글을
 * 볼 수 있는 사람", {@code ArticleComment.isSharedWith}); otherwise not even by the author of the post it is under.
 */
public final class SecretAccess {

    /** What stands in the place of a secret title or comment: the same words for both (user decision 2026-12-28). */
    public static final String HIDDEN = "비밀글입니다.";
    public static final String REFUSED = "비밀글입니다. 글쓴이와 관리자만 볼 수 있습니다.";

    private SecretAccess() {
    }

    public static boolean sees(boolean secret, Long authorId, Long viewerId, boolean moderator) {
        return !secret || moderator || (viewerId != null && viewerId.equals(authorId));
    }

    public static boolean sees(Article article, Long viewerId, boolean moderator) {
        return sees(article.isSecret(), article.getAuthorId(), viewerId, moderator);
    }

    public static boolean sees(ArticleComment comment, Long viewerId, boolean moderator) {
        return sees(comment.isSecret(), comment.getAuthorId(), viewerId, moderator) || comment.isSharedWith(viewerId);
    }

    /** Refuses (403) a secret post the viewer may not see. */
    public static void require(Article article, Long viewerId, boolean moderator) {
        if (!sees(article, viewerId, moderator)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, REFUSED);
        }
    }
}
