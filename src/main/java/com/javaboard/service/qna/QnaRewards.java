package com.javaboard.service.qna;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import jakarta.persistence.EntityManager;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;

/**
 * A Q&A question's reward in the post's transaction (a refusal undoes the post): held from the author when the
 * question is posted or its reward changed while no one else answered ({@link PointReason#QNA_HOLD}, refused next to
 * the field when the author cannot pay), given back when an unchosen question is deleted, carried along when a board
 * manager moves the question and left out of a copy (which holds nothing). The author cannot delete a question with a
 * chosen answer, nor its author the chosen answer; a board manager can, and nothing comes back (it was paid).
 */
@Component
public class QnaRewards {

    private final PointLedger ledger;
    private final CommentQueryService comments;
    private final EntityManager entityManager;

    public QnaRewards(PointLedger ledger, CommentQueryService comments, EntityManager entityManager) {
        this.ledger = ledger;
        this.comments = comments;
        this.entityManager = entityManager;
    }

    /** After the skin's fields are stored ({@link SkinFields}), so the reward is the one just typed. */
    @EventListener
    @Order(ArticleSavedEvent.AFTER_FIELDS)
    public void onSaved(ArticleSavedEvent event) {
        if (!QnaBoardSkin.ID.equals(event.board().getSkin())) {
            return;
        }
        var article = entityManager.find(Article.class, event.articleId());
        var authorId = article.getAuthor().getId();
        var refId = String.valueOf(article.getId());
        long held = -ledger.total(authorId, PointReason.QNA_HOLD, refId);
        long reward = QnaBoardSkin.reward(article);
        if (reward == held) {
            return;
        }
        if (QnaBoardSkin.chosen(article) != null || comments.answered(article.getBoard().getId(), List.of(article.getId())).contains(article.getId())) {
            throw refused("답변이 달린 질문은 포인트를 바꿀 수 없습니다.");
        }
        long delta = held - reward;
        try {
            ledger.apply(new PointChange(authorId, delta < 0 ? PointEntryType.USE : PointEntryType.CANCEL, delta,
                    PointReason.QNA_HOLD, refId, event.board().getId(), null, false, true));
        } catch (BusinessException e) {
            throw refused(e.getMessage());
        }
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        var article = entityManager.find(Article.class, event.articleId());
        if (article == null || article.getAuthor() == null) {
            return;
        }
        // A chosen question's reward was paid, also after the board left the Q&A skin.
        boolean chosen = QnaBoardSkin.chosen(article) != null;
        if (chosen && event.byAuthor() && isQna(article)) {
            throw new BusinessException(HttpStatus.CONFLICT, "답변을 채택한 질문은 삭제할 수 없습니다.");
        }
        if (!chosen) {
            ledger.takeBack(article.getAuthor().getId(), PointReason.QNA_HOLD, String.valueOf(article.getId()),
                    event.boardId());
        }
    }

    @EventListener
    public void onCommentDeleting(CommentDeletingEvent event) {
        if (!event.byAuthor()) {
            return;
        }
        var article = entityManager.find(Article.class, event.articleId());
        if (article != null && isQna(article) && event.commentId().equals(QnaBoardSkin.chosen(article))) {
            throw new BusinessException(HttpStatus.CONFLICT, "채택된 답변은 삭제할 수 없습니다.");
        }
    }

    /**
     * A copy on a Q&A board holds no reward and has no chosen answer; a move takes the held reward of an unchosen
     * question to the new post (the original is deleted right after and gives nothing back).
     */
    @EventListener
    public void onCopied(ArticleCopiedEvent event) {
        if (!QnaBoardSkin.ID.equals(event.target().getSkin())) {
            return;
        }
        var source = entityManager.find(Article.class, event.sourceId());
        var copy = entityManager.find(Article.class, event.copyId());
        var authorId = source.getAuthor() == null ? null : source.getAuthor().getId();
        if (event.move() && authorId != null && QnaBoardSkin.chosen(source) == null) {
            ledger.takeBack(authorId, PointReason.QNA_HOLD, String.valueOf(source.getId()), source.getBoard().getId())
                    .ifPresent(back -> ledger.apply(new PointChange(authorId, PointEntryType.USE, -back.getDeltaPoints(),
                            PointReason.QNA_HOLD, String.valueOf(copy.getId()), event.target().getId(), null, false,
                            false)));
            return;
        }
        if (!event.move()) {
            var cleared = new HashMap<ExtraColumn, Object>();
            cleared.put(QnaBoardSkin.REWARD, null);
            cleared.put(QnaBoardSkin.CHOSEN, null);
            copy.useExtras(copy.getExtras().with(cleared));
        }
    }

    private static boolean isQna(Article article) {
        return QnaBoardSkin.ID.equals(article.getBoard().getSkin());
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "extras[reward]", message);
    }
}
