package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Who sees a secret post or comment: its own author, top administrators, the board's managers and who handles the
 * post ({@code moderator}, {@code BoardPermissions.moderate}: {@link PostHandler}).
 * Never anyone else, not even the author of the post a secret comment or reply is under.
 */
public final class SecretAccess {

    public static final String HIDDEN_ARTICLE = "비밀글입니다.";
    public static final String HIDDEN_COMMENT = "비밀 댓글입니다.";
    public static final String REFUSED = "비밀글입니다. 쓴 사람과 관리자만 볼 수 있습니다.";

    private SecretAccess() {
    }

    public static boolean sees(boolean secret, Long authorId, Long viewerId, boolean moderator) {
        return !secret || moderator || (viewerId != null && viewerId.equals(authorId));
    }

    public static boolean sees(Article article, Long viewerId, boolean moderator) {
        return sees(article.isSecret(), article.getAuthorId(), viewerId, moderator);
    }

    public static boolean sees(ArticleComment comment, Long viewerId, boolean moderator) {
        return sees(comment.isSecret(), comment.getAuthorId(), viewerId, moderator);
    }

    /** Refuses (403) a secret post the viewer may not see. */
    public static void require(Article article, Long viewerId, boolean moderator) {
        if (!sees(article, viewerId, moderator)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, REFUSED);
        }
    }
}
