package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleScrap;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleScrapRepository;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Members' scraps (스크랩): a member keeps a post they may read on a board that allows scraps, and takes it back from
 * the post or the my page (also after the board stopped allowing them). Administrator accounts do not scrap. A post's
 * scraps go with it ({@link ArticleDeletingEvent}), and follow it when it is moved ({@link ArticleCopiedEvent}); a board
 * with posts cannot be deleted, so none outlive their board.
 */
@Service
public class ArticleScrapService {

    public static final String NOT_ALLOWED = "이 게시판의 글은 스크랩할 수 없습니다.";
    public static final String NOT_FOUND = "스크랩을 찾을 수 없습니다.";

    private final ArticleScrapRepository scraps;
    private final ArticleQueryService articles;

    public ArticleScrapService(ArticleScrapRepository scraps, ArticleQueryService articles) {
        this.scraps = scraps;
        this.articles = articles;
    }

    /** Whether the member keeps the post; {@code null} when no button is shown (board off, administrators). */
    @Transactional(readOnly = true)
    public Boolean state(Board board, Long articleId, Long memberId, boolean administrator) {
        if (!board.allowsScraps() || administrator) {
            return null;
        }
        return memberId != null && scraps.existsByUserIdAndArticleId(memberId, articleId);
    }

    /** Keeps the post (nothing when it is already kept); 404 when the post is not on the board or not readable. */
    @Transactional
    public void scrap(Board board, Long articleId, Long memberId, BoardPermissions permissions) {
        if (!permissions.read()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다.");
        }
        var article = articles.findVisible(board, articleId, memberId, permissions.manage());
        if (!board.allowsScraps()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NOT_ALLOWED);
        }
        if (memberId == null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "회원만 스크랩할 수 있습니다.");
        }
        if (!scraps.existsByUserIdAndArticleId(memberId, article.getId())) {
            try {
                scraps.saveAndFlush(new ArticleScrap(memberId, board.getId(), article.getId()));
            } catch (DataIntegrityViolationException doubleClick) {
                // The same member's other request kept it first.
            }
        }
    }

    /** Takes back the member's scrap of the post (nothing when there is none). */
    @Transactional
    public void unscrap(Long articleId, Long memberId) {
        scraps.deleteMine(memberId, articleId);
    }

    /** Takes back one of the member's scraps by its id (the my page); 404 when it is not theirs. */
    @Transactional
    public void remove(Long scrapId, Long memberId) {
        if (scraps.deleteMineById(memberId, scrapId) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND);
        }
    }

    /** A moved post keeps its scraps: they point to the new post before the original is deleted. A copy gets none. */
    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        if (event.move()) {
            scraps.moveToPost(event.sourceId(), event.copyId(), event.target().getId());
        }
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        scraps.deleteByArticle(event.articleId());
    }
}
