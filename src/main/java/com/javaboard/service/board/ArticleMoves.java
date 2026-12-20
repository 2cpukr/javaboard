package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleMove;
import com.javaboard.repository.board.ArticleMoveRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * The old address of a moved post leads to its new post (V90 {@code article_moves}): a move keeps where the post went
 * ({@link ArticleCopiedEvent}), a post moved again takes its earlier entries along, and an entry goes when its new post
 * is deleted ({@link ArticleDeletingEvent}). The post page answers an old address with a permanent redirect
 * ({@code BoardErrorAdvice}).
 */
@Component
public class ArticleMoves {

    private final ArticleMoveRepository moves;
    private final BoardDirectory boards;

    public ArticleMoves(ArticleMoveRepository moves, BoardDirectory boards) {
        this.moves = moves;
        this.boards = boards;
    }

    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        if (!event.move()) {
            return;
        }
        moves.repoint(event.sourceId(), event.copyId(), event.target().getId());
        moves.save(new ArticleMove(event.sourceId(), event.copyId(), event.target().getId()));
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        moves.deleteLeadingTo(event.articleId());
    }

    /** The address of the post the post {@code oldId} was moved to ({@code /boards/<code>/<id>}), if it was moved. */
    @Transactional(readOnly = true)
    public Optional<String> newAddress(Long oldId) {
        return moves.findByOldArticleId(oldId).flatMap(move -> boards.byId(move.getNewBoardId())
                .map(board -> "/boards/" + board.code() + "/" + move.getNewArticleId()));
    }
}
