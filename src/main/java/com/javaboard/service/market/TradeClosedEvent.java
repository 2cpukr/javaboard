package com.javaboard.service.market;

import com.javaboard.domain.board.Board;

/** Published by {@link MarketTrades} in its transaction when a trade ends (완료, 미판매); the seller is {@code null} once purged. */
public record TradeClosedEvent(Board board, Long articleId, Long sellerId, MarketStatus status) {
}
