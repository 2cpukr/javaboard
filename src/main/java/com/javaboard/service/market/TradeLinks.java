package com.javaboard.service.market;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ArticleHead;

import java.util.List;

/**
 * What else a seller may do with their 중고장터 post while its trade is open, a bean of a site or module: links beside
 * "끌어 올리기" on the post's page. Asked only for the post's author, on the web.
 */
public interface TradeLinks {

    /** @param note said after the link, {@code null} for nothing */
    record TradeLink(String label, String url, String note) {
    }

    List<TradeLink> of(Board board, ArticleHead article);
}
