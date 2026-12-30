package com.javaboard.service.market;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * A 중고장터 post's trade status (the 완료, 보류, 미판매 buttons): its author or a board manager switches it. Closing
 * (완료, 미판매) is for good: the post turns secret and gives its author part of its price back ({@link MarketRefunds});
 * {@link TradeClosedEvent} tells the rest. A deal that may still fall through is 보류 (user decision 2026-12-30).
 * Audited {@code MARKET_STATUS_CHANGE}. A closed post stays secret when edited. Switching is no edit of the post (its time stays).
 */
@Service
public class MarketTrades {

    private final ArticleQueryService articles;
    private final MarketBoardSkin skin;
    private final MarketRefunds refunds;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public MarketTrades(ArticleQueryService articles, MarketBoardSkin skin, MarketRefunds refunds,
                        AuditRecorder auditRecorder, EntityManager entityManager, ApplicationEventPublisher events) {
        this.events = events;
        this.articles = articles;
        this.skin = skin;
        this.refunds = refunds;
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
                    ? "거래가 끝난 글은 상태를 바꿀 수 없습니다." : "이미 " + current.label() + " 상태입니다.");
        }
        article.noteExtras(article.getExtras().with(Map.of(MarketBoardSkin.STATUS, next.name())));
        if (next.closed()) {
            article.markSecret(true);
            refunds.pay(article, skin.refundPercent(board, article.getAuthorId()));
        }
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
        old.noteExtras(old.getExtras().with(Map.of(MarketBoardSkin.STATUS, MarketStatus.RELISTED.name())));
        old.markSecret(true);
        auditRecorder.recordBoardAction(AuditAction.MARKET_STATUS_CHANGE, entityManager.getReference(User.class, memberId),
                board.getId(), old.getId(), "board=" + board.getCode() + ", from=" + current + ", status="
                        + MarketStatus.RELISTED);
    }

    /**
     * A new post is on sale by name, which tells it from those written before the board became a 중고장터
     * ({@link MarketSales}). An edit never opens a closed trade again (a board where authors choose secrecy would let them).
     */
    @EventListener
    public void onArticleSaved(ArticleSavedEvent event) {
        if (MarketBoardSkin.ID.equals(event.board().getSkin())) {
            var article = articles.find(event.board(), event.articleId());
            if (event.created()) {
                article.noteExtras(article.getExtras().with(Map.of(MarketBoardSkin.STATUS, MarketStatus.SELLING.name())));
            } else if (MarketBoardSkin.status(article).closed()) {
                article.markSecret(true);
            }
        }
    }
}
