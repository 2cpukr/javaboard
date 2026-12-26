package com.javaboard.service.market;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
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
 * (완료, 미판매) is for good: the post turns secret and its author gets back the board's share of what writing it
 * cost ({@link PointReason#MARKET_REFUND}, once); {@link TradeClosedEvent} tells the rest. Audited {@code MARKET_STATUS_CHANGE}. A closed post stays secret
 * when edited, and its author deleting it gives the refund back (deleting already returns the whole cost).
 */
@Service
public class MarketTrades {

    private final ArticleQueryService articles;
    private final MarketBoardSkin skin;
    private final PointLedger ledger;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public MarketTrades(ArticleQueryService articles, MarketBoardSkin skin, PointLedger ledger,
                        AuditRecorder auditRecorder, EntityManager entityManager, ApplicationEventPublisher events) {
        this.events = events;
        this.articles = articles;
        this.skin = skin;
        this.ledger = ledger;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
    }

    @Transactional
    public void change(Board board, Long articleId, Long memberId, boolean manager, MarketStatus next) {
        if (!MarketBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        var article = articles.findVisible(board, articleId, memberId, manager);
        BoardAccess.require(manager || article.isWrittenBy(memberId), "글을 쓴 회원만 거래 상태를 바꿀 수 있습니다.");
        // One change at a time, so a trade is closed (and refunded) once even when clicked twice at once.
        entityManager.refresh(article, LockModeType.PESSIMISTIC_WRITE);
        var current = MarketBoardSkin.status(article);
        if (!current.canBecome(next)) {
            throw new BusinessException(HttpStatus.CONFLICT, current.closed()
                    ? "거래가 끝난 글은 상태를 바꿀 수 없습니다." : "이미 " + current.label() + " 상태입니다.");
        }
        long refund = 0;
        if (next.closed()) {
            refund = skin.refund(board, article);
            if (refund > 0) {
                ledger.apply(PointChange.once(article.getAuthorId(), refund, PointReason.MARKET_REFUND,
                        String.valueOf(articleId), board.getId()));
            }
            article.markSecret(true);
        }
        article.useExtras(article.getExtras().with(Map.of(MarketBoardSkin.STATUS, next.name())));
        auditRecorder.recordBoardAction(AuditAction.MARKET_STATUS_CHANGE, entityManager.getReference(User.class, memberId),
                board.getId(), articleId, "board=" + board.getCode() + ", from=" + current + ", status=" + next
                        + ", refund=" + refund);
        if (next.closed()) {
            events.publishEvent(new TradeClosedEvent(board, articleId, article.getAuthorId(), next));
        }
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

    /** Its author deleting a post gets back what writing it cost, so the refund on closing it goes back. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (event.byAuthor()) {
            ledger.takeBack(event.memberId(), PointReason.MARKET_REFUND, String.valueOf(event.articleId()), event.boardId());
        }
    }
}
