package com.javaboard.service.qna;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;

/**
 * Gives a Q&A question's held reward back to its author when nobody commented on it (no live comment but the site's
 * note on a moved post, the author's
 * own included) within the board's {@link QnaBoardSkin#REFUND_DAYS} days of asking (skin option, default 30, 0 never);
 * a question with any comment keeps its reward until an answer is chosen. Once a day ({@code javaboard.qna.refund-cron}), {@value #BATCH} questions at a time, each in its own
 * transaction. The held points come back as a {@link PointReason#QNA_HOLD} cancel entry and the question's reward is
 * cleared, so it shows none and choosing an answer later pays nothing.
 */
@Component
public class QnaRefunds {

    static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(QnaRefunds.class);
    private static final String NO_COMMENT = "not exists (select c.id from ArticleComment c where c.boardId = a.board.id "
            + "and c.article.id = a.id and c.deleted = false and c.note = false)";

    private final PointLedger ledger;
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;
    private final BoardSkins skins;

    public QnaRefunds(PointLedger ledger, EntityManager entityManager, TransactionTemplate transactions,
                      BoardSkins skins) {
        this.skins = skins;
        this.ledger = ledger;
        this.entityManager = entityManager;
        this.transactions = transactions;
    }

    /** Returns how many questions got their reward back. */
    @Scheduled(cron = "${javaboard.qna.refund-cron:0 20 4 * * *}")
    @JobLabel("Q&A 댓글 없는 질문 포인트 돌려주기")
    public int refundDue() {
        var boards = transactions.execute(status -> entityManager.createQuery(
                "select b from Board b where b.skin = :skin", Board.class).setParameter("skin", QnaBoardSkin.ID)
                .getResultList());
        int refunded = 0;
        for (var board : boards) {
            long days = skins.of(QnaBoardSkin.ID).optionValues(board).number(QnaBoardSkin.REFUND_DAYS);
            if (days > 0) {
                refunded += refundDue(board.getId(), Instant.now().minus(Duration.ofDays(days)));
            }
        }
        return refunded;
    }

    private int refundDue(Long boardId, Instant before) {
        int refunded = 0;
        Long after = 0L;
        while (true) {
            var from = after;
            var ids = transactions.execute(status -> entityManager.createQuery(
                    "select a.id from ArticleSummary a where a.board.id = :boardId and a.extras.number1 > 0 "
                            + "and a.extras.number2 is null and a.createdAt < :before and a.id > :after and " + NO_COMMENT
                            + " order by a.id", Long.class).setParameter("boardId", boardId)
                    .setParameter("before", before).setParameter("after", from).setMaxResults(BATCH).getResultList());
            for (var id : ids) {
                try {
                    if (Boolean.TRUE.equals(transactions.execute(status -> refund(id, before)))) {
                        refunded++;
                    }
                } catch (RuntimeException e) {
                    log.warn("The reward of question {} could not be given back: {}", id, e.toString());
                }
            }
            if (ids.size() < BATCH) {
                return refunded;
            }
            after = ids.get(ids.size() - 1);
        }
    }

    /** Checked again under the post's lock, so a comment written meanwhile keeps the reward. */
    private boolean refund(Long id, Instant before) {
        var article = entityManager.find(Article.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (article == null || !QnaBoardSkin.ID.equals(article.getBoard().getSkin()) || QnaBoardSkin.chosen(article) != null
                || QnaBoardSkin.reward(article) <= 0 || !article.getCreatedAt().isBefore(before)
                || entityManager.createQuery("select count(c) from ArticleComment c where c.boardId = :boardId "
                        + "and c.article.id = :id and c.deleted = false and c.note = false", Long.class)
                .setParameter("boardId", article.getBoard().getId()).setParameter("id", id).getSingleResult() > 0) {
            return false;
        }
        if (article.getAuthor() != null) {
            ledger.takeBack(article.getAuthor().getId(), PointReason.QNA_HOLD, String.valueOf(id), article.getBoard().getId());
        }
        var cleared = new HashMap<ExtraColumn, Object>();
        cleared.put(QnaBoardSkin.REWARD, null);
        article.noteExtras(article.getExtras().with(cleared));
        return true;
    }
}
