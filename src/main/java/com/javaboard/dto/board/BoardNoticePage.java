package com.javaboard.dto.board;

import java.util.Map;

/**
 * The administrators' notice screen of a board: the board, one page of its list and its site-wide notices (전체 공지,
 * by post id, whatever their period).
 */
public record BoardNoticePage(BoardSummary board, ArticleListView list, Map<Long, SiteNoticeView> siteNotices) {
}
