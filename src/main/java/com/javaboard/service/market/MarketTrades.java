package com.javaboard.service.market;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.member.User;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.PointLedger;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Map;

/**
 * A 중고장터 post's trade status (the 완료, 보류, 미판매 buttons): its author or a board manager switches it. Closing
 * (완료, 미판매) turns the post secret; {@link TradeClosedEvent} tells the rest. Back on sale (a deal that fell through)
 * it is open again, unless its author wrote it secret or it was put up again as another post. Nothing paid for
 * writing comes back (user decision 2026-12-28); what trades closed before that got ({@link PointReason#MARKET_REFUND})
 * goes back when the post is reopened or deleted by its author. Audited {@code MARKET_STATUS_CHANGE}. A closed post
 * stays secret when edited. Switching is no edit of the post (its time stays).
 */
@Service
public class MarketTrades {

    /** Set on a post that was secret before its trade closed. */
    private static final ExtraColumn WAS_SECRET = ExtraColumn.TEXT_3;

    private final ArticleQueryService articles;
    private final MarketRelists relists;
    private final PointLedger ledger;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public MarketTrades(ArticleQueryService articles, MarketRelists relists, PointLedger ledger,
                        AuditRecorder auditRecorder, EntityManager entityManager, ApplicationEventPublisher events) {
        this.events = events;
        this.articles = articles;
        this.relists = relists;
        this.ledger = ledger;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
    }

    @Transactional
    public void change(Board board, Long articleId, Long memberId, boolean manager, MarketStatus next) {
        if (!MarketBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        if (next == MarketStatus.RELISTED) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "거래 상태를 고르세요.");
        }
        var article = articles.findVisible(board, articleId, memberId, manager);
        BoardAccess.require(manager || article.isWrittenBy(memberId), "글을 쓴 회원만 거래 상태를 바꿀 수 있습니다.");
        // One change at a time, so a trade is closed once even when clicked twice at once.
        entityManager.refresh(article, LockModeType.PESSIMISTIC_WRITE);
        var current = MarketBoardSkin.status(article);
        if (!current.canBecome(next)) {
            throw new BusinessException(HttpStatus.CONFLICT, current.closed()
                    ? "거래가 끝난 글은 판매중으로만 바꿀 수 있습니다." : "이미 " + current.label() + " 상태입니다.");
        }
        if (current.closed()) {
            reopen(board, article);
        } else if (next.closed()) {
            close(article);
        }
        article.noteExtras(article.getExtras().with(Map.of(MarketBoardSkin.STATUS, next.name())));
        auditRecorder.recordBoardAction(AuditAction.MARKET_STATUS_CHANGE, entityManager.getReference(User.class, memberId),
                board.getId(), articleId, "board=" + board.getCode() + ", from=" + current + ", status=" + next);
        if (next.closed()) {
            events.publishEvent(new TradeClosedEvent(board, articleId, article.getAuthorId(), next));
        }
    }

    /**
     * Notes on a post, locked by the caller, what it was put up again as. One still open closes with it, secret like
     * any closed trade but with no word to its commenters: nothing was sold (user decision 2026-12-28).
     */
    @Transactional
    public void relisted(Board board, Article old, Long memberId, Long newId) {
        old.noteExtras(old.getExtras().with(Map.of(MarketRelists.RELISTED, String.valueOf(newId))));
        var current = MarketBoardSkin.status(old);
        if (current.closed()) {
            return;
        }
        close(old);
        old.noteExtras(old.getExtras().with(Map.of(MarketBoardSkin.STATUS, MarketStatus.RELISTED.name())));
        auditRecorder.recordBoardAction(AuditAction.MARKET_STATUS_CHANGE, entityManager.getReference(User.class, memberId),
                board.getId(), old.getId(), "board=" + board.getCode() + ", from=" + current + ", status="
                        + MarketStatus.RELISTED);
    }

    /** Only its author, the board's managers and its commenters see it from now; whether it was secret before is kept. */
    private static void close(Article article) {
        article.noteExtras(article.getExtras().with(Collections.singletonMap(WAS_SECRET, article.isSecret() ? "1" : null)));
        article.markSecret(true);
    }

    private void reopen(Board board, Article article) {
        if (relists.again(article).postId() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "다시 올린 글이 있어 판매중으로 바꿀 수 없습니다.");
        }
        if (article.getAuthorId() != null) {
            ledger.takeBack(article.getAuthorId(), PointReason.MARKET_REFUND, String.valueOf(article.getId()), board.getId());
        }
        article.markSecret(article.getExtras().get(WAS_SECRET) != null);
    }

    /** An edit never opens a closed trade again (a board where authors choose secrecy would let them). */
    @EventListener
    public void onArticleSaved(ArticleSavedEvent event) {
        if (!event.created() && MarketBoardSkin.ID.equals(event.board().getSkin())) {
            var article = articles.find(event.board(), event.articleId());
            if (MarketBoardSkin.status(article).closed()) {
                article.markSecret(true);
            }
        }
    }

    /** What closing the trade gave back before 2026-12-28 goes back with the post. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (event.byAuthor()) {
            ledger.takeBack(event.memberId(), PointReason.MARKET_REFUND, String.valueOf(event.articleId()), event.boardId());
        }
    }
}
