package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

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

    /**
     * The posts a search may find for this viewer: a post closed to others ({@code BoardSkin.closedNotice}) only by its
     * title, which they still see, so its text cannot be guessed word by word.
     */
    public Specification<Article> searchable(SearchWords words, Long viewerId, boolean moderator) {
        Specification<Article> all = (root, query, cb) -> cb.conjunction();
        if (moderator) {
            return all;
        }
        var byTitle = TextMatch.<Article>everyWord(words, List.of(TextMatch.attribute("title")));
        for (var skin : skins.all()) {
            var open = skin.openPosts();
            if (open.isPresent()) {
                all = all.and(notOn(skin.id()).or(open.get()).or(byTitle).or(writtenBy(viewerId)));
            }
        }
        return all;
    }

    private static Specification<Article> notOn(String skin) {
        return (root, query, cb) -> {
            var ids = query.subquery(Long.class);
            var board = ids.from(Board.class);
            ids.select(board.get("id")).where(cb.equal(board.get("skin"), skin));
            return cb.not(root.get("board").get("id").in(ids));
        };
    }

    private static Specification<Article> writtenBy(Long viewerId) {
        return (root, query, cb) -> viewerId == null ? cb.disjunction() : cb.equal(root.get("author").get("id"), viewerId);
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
