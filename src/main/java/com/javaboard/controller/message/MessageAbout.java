package com.javaboard.controller.message;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** The title a message about a post starts with (쪽지 쓰기 from a name on a 중고장터 post): the post's own, when the writer may read it. */
@Component
class MessageAbout {

    private final BoardAccess access;
    private final ArticleQueryService articles;

    MessageAbout(BoardAccess access, ArticleQueryService articles) {
        this.access = access;
        this.articles = articles;
    }

    /** Empty without a post, or for one that is gone or not open to the writer. */
    String title(Authentication writer, Long memberId, String boardCode, Long articleId) {
        if (boardCode == null || articleId == null) {
            return "";
        }
        try {
            var board = access.openReadable(boardCode, writer);
            var moderator = access.permissions(writer, board).moderate();
            return articles.visibleTitle(board, articleId, memberId, moderator);
        } catch (BusinessException unreadable) {
            return "";
        }
    }
}
