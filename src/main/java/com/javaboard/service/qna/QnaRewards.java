package com.javaboard.service.qna;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.skin.SkinFieldsSavedEvent;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;

/**
 * A Q&A question's reward in the post's transaction (a refusal undoes the post): held from the author when the
 * question is posted or its reward changed while no one else answered (what it is lowered by comes back whole, user
 * decision 2026-12-28; {@link PointReason#QNA_HOLD}, refused next to
 * the field when the author cannot pay), given back when an unchosen question is deleted (the board's
 * {@link QnaBoardSkin#REFUND_PERCENT} of it, also when a board manager deletes it: user decision 2026-12-28), carried along when a board
 * manager moves the question and left out of a copy (which holds nothing). The author cannot delete a question with a
 * chosen answer, nor its author the chosen answer; a board manager can, and nothing comes back (it was paid).
 */
@Component
public class QnaRewards {

    private final QnaHolds holds;
    private final CommentQueryService comments;
    private final EntityManager entityManager;
    private final QnaBoardSkin skin;

    public QnaRewards(QnaBoardSkin skin, QnaHolds holds, CommentQueryService comments, EntityManager entityManager) {
        this.skin = skin;
        this.holds = holds;
        this.comments = comments;
        this.entityManager = entityManager;
    }

    @EventListener
    public void onSaved(SkinFieldsSavedEvent event) {
        if (!QnaBoardSkin.ID.equals(event.board().getSkin())) {
            return;
        }
        var article = event.article();
        long held = holds.held(article, event.before());
        long reward = QnaBoardSkin.reward(article);
        if (reward == held) {
            return;
        }
        if (QnaBoardSkin.chosen(article) != null || comments.answered(article.getBoard().getId(), List.of(article.getId())).contains(article.getId())) {
            throw refused("답변이 달린 질문은 포인트를 바꿀 수 없습니다.");
        }
        if (reward > held && QnaBoardSkin.over(article, skin.paidDays(article.getBoard()))) {
            throw refused("채택 포인트를 주는 기간이 지난 질문입니다.");
        }
        try {
            holds.change(article, reward - held, event.board().getId(), true);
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
            boolean part = isQna(article);
            if (part) {
                entityManager.lock(article, LockModeType.PESSIMISTIC_WRITE); // deleted twice at once: given back once
            }
            holds.release(article, event.boardId(), part ? skin.refundPercent(article.getBoard()) : 100);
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
        if (event.move() && source.getAuthor() != null && QnaBoardSkin.chosen(source) == null) {
            long held = holds.release(source, source.getBoard().getId());
            if (held > 0) {
                holds.change(copy, held, event.target().getId(), false);
            }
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
