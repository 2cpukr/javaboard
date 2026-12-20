package com.javaboard.dto.app;

import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * One page of a board's list for the app: the group and site-wide notices of other boards ({@code globalNotices},
 * each with its own board, every page while not searching), the board's own notices (first page, not searching) and
 * posts.
 */
@Schema(description = "글 목록 한 페이지")
public record AppArticlePage(
        @Schema(description = "그룹·전체 공지(다른 게시판의 글, boardCode로 열기). 검색 중이 아니면 페이지마다, 게시판 공지 위에")
        List<RecentArticle> globalNotices,
        List<ArticleRow> notices, List<ArticleRow> rows, long total, int page, int totalPages) {

    public static AppArticlePage of(List<RecentArticle> globalNotices, ArticleListView list) {
        return new AppArticlePage(globalNotices, list.notices(), list.rows(), list.total(), list.navigation().current(),
                list.navigation().total());
    }
}
