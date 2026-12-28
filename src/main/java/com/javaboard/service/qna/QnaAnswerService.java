package com.javaboard.service.qna;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.member.User;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;

/**
 * A Q&A question's author chooses one answer: a live comment by another member, once and for good. The reward held
 * from the author ({@link QnaHolds}) goes to the answer's author less the board's fee
 * ({@link PointReason#QNA_REWARD}; the fee is gone), or to nobody once the board's {@link QnaBoardSkin#PAID_DAYS} are
 * over (not back to the asker, who could wait for it), the comment is stored as the question's chosen answer, and the
 * choice is audited {@code QNA_ANSWER_CHOOSE}, and the answer's author is told ({@link NotificationType#ANSWER_CHOSEN}).
 */
@Service
public class QnaAnswerService {

    private final ArticleQueryService articles;
    private final CommentQueryService comments;
    private final BoardSkins skins;
    private final PointLedger ledger;
    private final QnaHolds holds;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;
    private final NotificationService notifications;

    public QnaAnswerService(ArticleQueryService articles, CommentQueryService comments, BoardSkins skins,
                            PointLedger ledger, QnaHolds holds, AuditRecorder auditRecorder, EntityManager entityManager,
                            NotificationService notifications) {
        this.notifications = notifications;
        this.articles = articles;
        this.comments = comments;
        this.skins = skins;
        this.ledger = ledger;
        this.holds = holds;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
    }

    @Transactional
    public void choose(Board board, Long articleId, Long commentId, Long memberId) {
        if (!QnaBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        var article = articles.find(board, articleId);
        if (!article.isWrittenBy(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "질문을 쓴 회원만 답변을 채택할 수 있습니다.");
        }
        // One choice even when the author clicks twice at once.
        entityManager.refresh(article, LockModeType.PESSIMISTIC_WRITE);
        if (QnaBoardSkin.chosen(article) != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 답변을 채택했습니다.");
        }
        var comment = comments.find(article.getBoard().getId(), articleId, commentId);
        if (comment.isDeleted() || comment.getAuthorId() == null) {
            throw new BusinessException(HttpStatus.CONFLICT, "삭제된 댓글은 채택할 수 없습니다.");
        }
        if (comment.isNote()) {
            throw new BusinessException(HttpStatus.CONFLICT, "안내 댓글은 채택할 수 없습니다.");
        }
        if (comment.isWrittenBy(memberId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내 댓글은 채택할 수 없습니다.");
        }
        var refId = String.valueOf(articleId);
        long reward = holds.held(article);
        var options = skins.of(board.getSkin()).optionValues(board);
        int fee = (int) options.number(QnaBoardSkin.FEE_PERCENT);
        boolean over = QnaBoardSkin.over(article, options.number(QnaBoardSkin.PAID_DAYS));
        long paid = over ? 0 : QnaBoardSkin.payout(reward, fee);
        ledger.apply(new PointChange(comment.getAuthorId(), PointEntryType.EARN, paid, PointReason.QNA_REWARD, refId,
                board.getId(), PointReason.QNA_REWARD.label() + (fee > 0 ? " (수수료 " + fee + "%)" : ""), true, false));
        var chosen = new HashMap<ExtraColumn, Object>();
        chosen.put(QnaBoardSkin.CHOSEN, commentId);
        if (over) {
            chosen.put(QnaBoardSkin.REWARD, null); // nobody was paid it, so the question no longer says it
        }
        article.noteExtras(article.getExtras().with(chosen));
        auditRecorder.recordBoardAction(AuditAction.QNA_ANSWER_CHOOSE, entityManager.getReference(User.class, memberId),
                board.getId(), commentId, "board=" + board.getCode() + ", article=" + articleId + ", reward=" + reward
                        + ", paid=" + paid);
        notifications.notify(comment.getAuthorId(), NotificationType.ANSWER_CHOSEN, memberId, commentId,
                PostLinks.comment(board.getCode(), articleId, commentId), paid > 0 ? "+" + paid + "점" : null);
    }
}
