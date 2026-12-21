package com.javaboard.dto.app;

import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/**
 * One page of a board's list for the app: the group and site-wide notices of other boards ({@code globalNotices},
 * each with its own board, every page while not searching), the board's own notices (first page, not searching) and
 * posts.
 */
@Schema(description = "글 목록 한 페이지")
public record AppArticlePage(
        @Schema(description = "그룹·전체 공지(다른 게시판의 글, boardCode로 열기). 검색 중이 아니면 페이지마다, 게시판 공지 위에")
        List<RecentArticle> globalNotices,
        List<ArticleRow> notices, List<ArticleRow> rows, long total, int page, int totalPages,
        @Schema(description = "스킨이 목록의 글에 붙이는 표시(글 id → text, done): 질문답변 채택, 장터 거래 상태, 구인 마감. 없으면 빈 값")
        Map<Long, RowBadge> badges) {

    public static AppArticlePage of(List<RecentArticle> globalNotices, ArticleListView list) {
        return new AppArticlePage(globalNotices, list.notices(), list.rows(), list.total(), list.navigation().current(),
                list.navigation().total(), Map.of());
    }

    public AppArticlePage withBadges(Map<Long, RowBadge> shown) {
        return new AppArticlePage(globalNotices, notices, rows, total, page, totalPages, shown);
    }
}
