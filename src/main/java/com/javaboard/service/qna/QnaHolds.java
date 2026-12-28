package com.javaboard.service.qna;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleExtras;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.partition.RetainedLogs;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;

/**
 * The points a Q&A question holds from its author ({@link PointReason#QNA_HOLD}), in the caller's transaction. The
 * ledger's entries add up to them until their month is past the retention period ({@code PointRetention}). A question
 * old enough for that goes by the reward written on it instead, which is what was held; {@link PointLedger#had} tells it
 * from a number another skin left in the same column, for which nobody paid.
 */
@Component
class QnaHolds {

    /** No entry is dropped before this ({@link RetainedLogs#EVIDENCE_MONTHS} whole months). */
    private static final Duration LEDGER_KEPT = Duration.ofDays(365L * RetainedLogs.EVIDENCE_MONTHS / 12);

    private final PointLedger ledger;

    QnaHolds(PointLedger ledger) {
        this.ledger = ledger;
    }

    /** What the question holds while {@code extras} are its values; a chosen one's reward is only what is written on it. */
    long held(Article article, ArticleExtras extras) {
        if (QnaBoardSkin.chosen(article) != null) {
            return QnaBoardSkin.reward(extras);
        }
        var authorId = authorId(article);
        if (authorId == null) {
            return 0;
        }
        return outlivesLedger(article) ? QnaBoardSkin.reward(extras)
                : -ledger.total(authorId, PointReason.QNA_HOLD, refId(article));
    }

    long held(Article article) {
        return held(article, article.getExtras());
    }

    /** Takes {@code points} more from the author, or gives them back (negative). {@code payable}: 403 when they cannot pay it. */
    void change(Article article, long points, Long boardId, boolean payable) {
        ledger.apply(new PointChange(authorId(article), points > 0 ? PointEntryType.USE : PointEntryType.CANCEL, -points,
                PointReason.QNA_HOLD, refId(article), boardId, null, false, payable));
        ledger.note(authorId(article), PointReason.QNA_HOLD, refId(article));
    }

    /** Gives back all that the question holds; returns how much that was. */
    long release(Article article, Long boardId) {
        return release(article, boardId, 100);
    }

    /** Gives back that much of what the question holds (the rest is gone); call it once, under the post's lock. */
    long release(Article article, Long boardId, int percent) {
        var authorId = authorId(article);
        if (authorId == null) {
            return 0;
        }
        if (percent == 100 && !outlivesLedger(article)) {
            return ledger.takeBack(authorId, PointReason.QNA_HOLD, refId(article), boardId)
                    .map(PointHistory::getDeltaPoints).orElse(0L);
        }
        long held = held(article);
        // Not a second time: a moved question is deleted right after.
        var cleared = new HashMap<ExtraColumn, Object>();
        cleared.put(QnaBoardSkin.REWARD, null);
        article.noteExtras(article.getExtras().with(cleared));
        return ledger.apply(new PointChange(authorId, PointEntryType.CANCEL, QnaBoardSkin.share(held, percent),
                PointReason.QNA_HOLD, refId(article), boardId, PointReason.QNA_HOLD.label() + " 회수"
                + (percent < 100 ? " (" + percent + "%)" : ""), false, false)).map(PointHistory::getDeltaPoints).orElse(0L);
    }

    private boolean outlivesLedger(Article article) {
        return QnaBoardSkin.ID.equals(article.getBoard().getSkin())
                && article.getCreatedAt().isBefore(Instant.now().minus(LEDGER_KEPT))
                && ledger.had(authorId(article), PointReason.QNA_HOLD, refId(article));
    }

    private static Long authorId(Article article) {
        return article.getAuthor() == null ? null : article.getAuthor().getId();
    }

    private static String refId(Article article) {
        return String.valueOf(article.getId());
    }
}
