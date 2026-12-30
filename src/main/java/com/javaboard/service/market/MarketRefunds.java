package com.javaboard.service.market;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.springframework.stereotype.Component;

/**
 * What a member gets back for ending a 중고장터 trade, 완료 or 미판매 alike: the board's share of what writing the post took
 * from them (user decision 2026-12-30), once for a post. Those who may put posts up again get nothing.
 */
@Component
public class MarketRefunds {

    private final PointLedger ledger;
    private final PointSettings settings;

    public MarketRefunds(PointLedger ledger, PointSettings settings) {
        this.ledger = ledger;
        this.settings = settings;
    }

    /** What ending the trade would give back; 0 for a post that took nothing. */
    long of(Article article, long percent) {
        if (percent == 0 || article.getAuthorId() == null || !settings.enabled()) {
            return 0;
        }
        return Math.max(0, -ledger.total(article.getAuthorId(), PointReason.ARTICLE_WRITE, target(article))) * percent / 100;
    }

    void pay(Article article, long percent) {
        long points = of(article, percent);
        if (points > 0) {
            ledger.apply(PointChange.once(article.getAuthorId(), points, PointReason.MARKET_REFUND, target(article), article.getBoard().getId()));
        }
    }

    private static String target(Article article) {
        return String.valueOf(article.getId());
    }
}
