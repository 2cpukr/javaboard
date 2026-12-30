package com.javaboard.service.market;

import com.javaboard.domain.board.Board;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.board.ArticleQueryService;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;

/**
 * What the seller of a 중고장터 post sold on its board, read only when someone presses the "i" beside the trade's status
 * (user decision 2026-12-30). Posts of the board's seller group have none: they are advertising more than trades between
 * members, and rarely marked.
 */
@Service
public class MarketSales {

    private final ArticleQueryService articles;
    private final ArticleSummaryRepository summaries;
    private final MarketBoardSkin skin;

    public MarketSales(ArticleQueryService articles, ArticleSummaryRepository summaries, MarketBoardSkin skin) {
        this.articles = articles;
        this.summaries = summaries;
        this.skin = skin;
    }

    @Schema(description = "판매자가 이 게시판에 올린 판매 글(다시 올린 글은 한 번만)과 그중 완료·보류·미판매 수")
    public record Counts(long posted, long sold, long held, long unsold) {
    }

    /** The counts of the post's seller, for whoever may see the post; 404 for one that has none. */
    @Transactional(readOnly = true)
    public Counts of(Board board, Long articleId, Long viewerId, boolean manager) {
        if (!MarketBoardSkin.ID.equals(board.getSkin())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        var article = articles.findVisible(board, articleId, viewerId, manager);
        if (article.getAuthorId() == null || skin.isDealer(board, article.getAuthorId())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "판매 기록이 없습니다.");
        }
        var counts = new HashMap<MarketStatus, Long>();
        long posted = 0;
        for (var row : summaries.countTrades(board.getId(), article.getAuthorId())) {
            counts.merge(MarketStatus.of(row[0]), (Long) row[1], Long::sum);
            posted += (Long) row[1];
        }
        return new Counts(posted, counts.getOrDefault(MarketStatus.SOLD, 0L), counts.getOrDefault(MarketStatus.HOLD, 0L),
                counts.getOrDefault(MarketStatus.UNSOLD, 0L));
    }
}
