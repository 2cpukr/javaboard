package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Who opens a post's content: everyone unless it is secret ({@link SecretAccess}) or its skin closed it
 * ({@code BoardSkin.closedNotice}, e.g. a job past its deadline); then its author, administrators, the board's
 * managers and whoever the skin also shows it to ({@code BoardSkin.showsSecretTo}, e.g. those who commented).
 */
@Component
public class SecretReaders {

    private final BoardSkins skins;

    public SecretReaders(BoardSkins skins) {
        this.skins = skins;
    }

    public boolean sees(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        return refusal(board, article, viewerId, moderator) == null;
    }

    /** Refuses (403) a post the viewer may not open; a closed one with its notice ({@link ClosedPostException}). */
    public void require(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        var refusal = refusal(board, article, viewerId, moderator);
        if (refusal != null) {
            throw refusal;
        }
    }

    private BusinessException refusal(Board board, ArticleHead article, Long viewerId, boolean moderator) {
        if (moderator || viewerId != null && article.isWrittenBy(viewerId)) {
            return null;
        }
        var skin = skins.of(board.getSkin());
        var notice = article.isSecret() ? null : skin.closedNotice(article);
        if (!article.isSecret() && notice == null || viewerId != null && skin.showsSecretTo(article, viewerId)) {
            return null;
        }
        return notice == null ? new BusinessException(HttpStatus.FORBIDDEN, SecretAccess.REFUSED)
                : new ClosedPostException(notice);
    }
}
